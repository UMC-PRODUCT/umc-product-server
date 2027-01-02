package com.umc.product.recruiting.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DisplayName("Recruiting 지원서 회원 전용 migration")
class RecruitingApplicationMemberOnlyMigrationTest extends RecruitingFormApplicationMigrationTestSupport {

    private static final String MEMBER_ONLY_MIGRATION_PATH =
        "db/migration/V2026.12.14.18.55__prepare_recruiting_application_member_only.sql";

    @BeforeEach
    void setUpRecruitingSchemaWithFormResponses() throws Exception {
        executeMigration();
        insertRoundFixtures();
        try (Connection connection = POSTGRES.createConnection(""); var statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE form_response (id BIGINT PRIMARY KEY);
                CREATE TABLE answer (id BIGINT PRIMARY KEY, form_response_id BIGINT NOT NULL REFERENCES form_response (id));
                CREATE TABLE answer_choice (id BIGINT PRIMARY KEY, answer_id BIGINT NOT NULL REFERENCES answer (id));
                INSERT INTO recruiting_application_form (
                    created_at, updated_at, recruiting_round_id, form_id, status
                ) VALUES
                    (CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 1, 200, 'PUBLISHED'),
                    (CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 2, 201, 'PUBLISHED');
                """);
            insertResponse(statement, 1000L);
            insertResponse(statement, 2000L);
            insertResponse(statement, 3000L);
        }
    }

    @Test
    @DisplayName("작성 중 지원서와 그 form 응답·답변만 지우고 제출한 지원서와 다른 form 응답은 남긴다")
    void deletesOnlyDraftApplicationsWithTheirResponses() throws Exception {
        try (Connection connection = POSTGRES.createConnection(""); var statement = connection.createStatement()) {
            insertLegacyMemberApplication(statement, 1, 1000L, "DRAFT", "A1B2C3");
            insertLegacyMemberApplication(statement, 2, 2000L, "SUBMITTED", "D4E5F6");
        }

        executeMigration(MEMBER_ONLY_MIGRATION_PATH);

        try (Connection connection = POSTGRES.createConnection(""); var statement = connection.createStatement()) {
            assertThat(longs(statement, "SELECT form_response_id FROM recruiting_application"))
                .containsExactly(2000L);
            assertThat(longs(statement, "SELECT id FROM form_response ORDER BY id")).containsExactly(2000L, 3000L);
            assertThat(longs(statement, "SELECT form_response_id FROM answer ORDER BY id"))
                .containsExactly(2000L, 3000L);
            assertThat(longs(statement, "SELECT answer_id FROM answer_choice ORDER BY id"))
                .containsExactly(2000L, 3000L);
            assertThat(statement.executeQuery("SELECT id FROM unrelated_domain_sentinel").next()).isTrue();
        }
    }

    @Test
    @DisplayName("지원 키 없는 회원 지원서와 지원 키를 쓰는 이전 이미지의 지원서를 모두 저장할 수 있다")
    void acceptsApplicationsFromBothImages() throws Exception {
        executeMigration(MEMBER_ONLY_MIGRATION_PATH);

        try (Connection connection = POSTGRES.createConnection(""); var statement = connection.createStatement()) {
            statement.executeUpdate("""
                INSERT INTO recruiting_application (
                    created_at, updated_at, recruiting_round_id, recruiting_application_form_id,
                    form_response_id, applicant_member_id, applicant_name, applicant_email,
                    first_choice, status, registration_status
                ) VALUES (
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 1, 1,
                    1000, 100, '지원자', 'applicant@example.com',
                    'PLAN', 'SUBMITTED', 'NOT_READY'
                )
                """);
            insertLegacyMemberApplication(statement, 2, 2000L, "SUBMITTED", "D4E5F6");

            assertThat(strings(statement, "SELECT application_key FROM recruiting_application ORDER BY id"))
                .containsExactly(null, "D4E5F6");
        }
    }

    @Test
    @DisplayName("익명 지원 컬럼과 제약은 이전 이미지를 위해 다음 배포까지 남긴다")
    void keepsAnonymousColumnsAndConstraintsForPreviousImage() throws Exception {
        executeMigration(MEMBER_ONLY_MIGRATION_PATH);

        try (Connection connection = POSTGRES.createConnection(""); var statement = connection.createStatement()) {
            assertThat(strings(statement, """
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'recruiting_application'
                """)).contains(
                "form_response_access_key",
                "privacy_term_id",
                "privacy_agreed_at",
                "application_key"
            );
            assertThat(strings(statement, """
                SELECT conname FROM pg_constraint
                WHERE conrelid = 'public.recruiting_application'::regclass
                """)).contains(
                "uk_recruiting_application_round_member",
                "uk_recruiting_application_round_email",
                "uk_recruiting_application_email_key",
                "recruiting_application_identity_mode_check",
                "recruiting_application_privacy_check",
                "recruiting_application_key_check"
            );
        }
    }

    private static void insertResponse(Statement statement, Long formResponseId) throws Exception {
        statement.executeUpdate("INSERT INTO form_response (id) VALUES (%d)".formatted(formResponseId));
        statement.executeUpdate("INSERT INTO answer (id, form_response_id) VALUES (%d, %d)"
            .formatted(formResponseId, formResponseId));
        statement.executeUpdate("INSERT INTO answer_choice (id, answer_id) VALUES (%d, %d)"
            .formatted(formResponseId, formResponseId));
    }

    private static void insertLegacyMemberApplication(
        Statement statement,
        int roundId,
        Long formResponseId,
        String status,
        String applicationKey
    ) throws Exception {
        statement.executeUpdate("""
            INSERT INTO recruiting_application (
                created_at, updated_at, recruiting_round_id, recruiting_application_form_id,
                form_response_id, applicant_member_id, applicant_name, applicant_email,
                first_choice, application_key, status, registration_status
            ) VALUES (
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, %d, %d,
                %d, 100, '지원자', 'applicant@example.com',
                'PLAN', '%s', '%s', 'NOT_READY'
            )
            """.formatted(roundId, roundId, formResponseId, applicationKey, status));
    }

    private static List<Long> longs(Statement statement, String sql) throws Exception {
        List<Long> values = new ArrayList<>();
        try (ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                values.add(result.getLong(1));
            }
        }
        return values;
    }

    private static List<String> strings(Statement statement, String sql) throws Exception {
        List<String> values = new ArrayList<>();
        try (ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                values.add(result.getString(1));
            }
        }
        return values;
    }
}
