package com.umc.product.test.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.umc.product.project.adapter.out.scheduler.MatchingRoundDeadlineScheduler;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.ProjectMatchingPopulationFixture;

/**
 * 테스트가 끝나면 골격까지 지워지므로, 클래스 시작 전에 컨텍스트를 버려 새 DB를 받고 시나리오를 한 테스트에 담는다.
 */
@TestPropertySource(properties = {
    "app.seed.enabled=true",
    "app.seed.email-domain=qa.test"
})
@DirtiesContext(classMode = ClassMode.BEFORE_CLASS)
@Import(CheapPasswordEncoderConfig.class)
class MatchingRehearsalIntegrationTest extends IntegrationTestSupport {

    @Autowired private MatchingRoundDeadlineScheduler scheduler;
    @Autowired private ProjectMatchingPopulationFixture populationFixture;
    @Autowired private TransactionTemplate transactionTemplate;

    private static final String QUOKKA = "쿼카";
    private static final List<String> PROJECT_TABLES = List.of(
        "project", "project_part_quota", "project_application_form", "form", "question", "project_member",
        "project_application", "form_response", "answer", "answer_choice", "project_matching_round");

    @Test
    @DisplayName("빈 DB에서 QA 계정과 디자인 매칭이 끝난 출발선을 만들고 쿼카 1차 개발 차수의 봇 지원·결정을 차례로 하며, 각 단계를 다시 부르면 아무것도 바꾸지 않는다")
    void rehearsalFromEmptyDatabase() throws Exception {
        // given
        JsonNode qa = post("/test/seed/qa").path("steps");
        assertThat(qa.findValuesAsText("status")).as(qa.toPrettyString()).doesNotContain("FAILED", "NOT_RUN");
        populationFixture.리허설_확정인원();

        // when
        JsonNode line = post("/test/seed/projects/starting-line");

        // then
        assertThat(line.path("failed").asInt()).as(line.toPrettyString()).isZero();
        assertThat(line.path("failedChapters").asInt()).as(line.path("chapters").toPrettyString()).isZero();
        assertThat(line.path("applied").asInt()).isEqualTo(59);
        assertThat(countByChapterAndStatus()).containsExactlyInAnyOrderEntriesOf(Map.of(
            "캥거루:IN_PROGRESS", 11L, "쿼카:IN_PROGRESS", 17L, "수달:IN_PROGRESS", 11L, "아홀로틀:IN_PROGRESS", 11L,
            "티라노:IN_PROGRESS", 9L));
        assertThat(count("""
            SELECT count(*) FROM project p
            WHERE (SELECT count(*) FROM project_part_quota q
                   WHERE q.project_id = p.id AND q.part IN ('WEB_PRODUCT_ENGINEER', 'MOBILE_PRODUCT_ENGINEER')) <> 1
               OR (SELECT count(*) FROM project_part_quota q
                   WHERE q.project_id = p.id AND q.part = 'DESIGN' AND q.quota = 1) <> 1
            """)).isZero();
        assertThat(count("""
            SELECT count(DISTINCT external_link) FROM project
            WHERE external_link LIKE 'https://example.com/umc-rehearsal/plan/%'
            """)).isEqualTo(59);

        assertThat(count("""
            SELECT count(*) FROM project_matching_round
            WHERE type = 'PLAN_DESIGN' AND result_publish_at < now()
              AND auto_decision_executed_at IS NOT NULL AND result_published_at IS NOT NULL
            """)).as("지부마다 디자인 4차수가 발표까지 끝나 있다").isEqualTo(20);
        assertThat(count("""
            SELECT count(*) FROM project_matching_round
            WHERE type = 'PLAN_DEVELOPER' AND starts_at > now()
              AND auto_decision_executed_at IS NULL AND result_published_at IS NULL
            """)).as("지부마다 개발자 4차수가 아직 시작 전이다").isEqualTo(20);
        assertThat(ids("""
            SELECT id FROM project_matching_round WHERE type = 'PLAN_DEVELOPER' AND phase <> 'RANDOM_MATCHING'
            """)).as("1~3차 선발 마감 알람이 운영 차수 등록과 같이 걸려 있다").hasSize(15).allMatch(scheduler::isScheduled);
        assertThat(count("""
            SELECT count(*) FROM project_member pm
            JOIN project p ON p.id = pm.project_id
            JOIN project_matching_round r ON r.id = pm.assigned_matching_round_id
            WHERE pm.part = 'DESIGN' AND pm.status = 'ACTIVE' AND pm.project_application_id IS NULL
              AND r.type = 'PLAN_DESIGN' AND r.chapter_id = p.chapter_id
              AND pm.decided_member_id = p.product_owner_member_id
            """)).as("프로젝트마다 디자이너 1명이 디자인 차수 선발 팀원으로 들어가 있다").isEqualTo(59);
        assertThat(count("SELECT count(*) FROM project_member")).as("개발자는 아직 팀이 없다").isEqualTo(59);
        assertThat(count("SELECT count(DISTINCT member_id) FROM project_member")).isEqualTo(59);
        assertThat(count("""
            SELECT count(*) FROM project_member pm JOIN challenger ch ON ch.member_id = pm.member_id
            WHERE ch.part <> 'DESIGN'
            """)).isZero();

        JsonNode kangaroo = line.path("chapters").get(0);
        assertThat(kangaroo.path("chapter").asText()).isEqualTo("캥거루");
        assertThat(kangaroo.path("applied").toString()).isEqualTo(
            "[\"INSERT_DESIGN_ROUNDS\",\"PLACE_DESIGNERS\",\"REGISTER_DEVELOPER_ROUNDS\"]");
        assertThat(List.of("DESIGN", "WEB_PRODUCT_ENGINEER", "MOBILE_PRODUCT_ENGINEER").stream()
            .map(part -> kangaroo.path("quotaTotals").path(part).asInt())).containsExactly(11, 54, 19);
        assertThat(kangaroo.path("designers").path("withTeam").asInt()).isEqualTo(11);
        assertThat(kangaroo.path("designers").path("teamless")).hasSize(1);
        assertThat(kangaroo.path("designers").path("projectsWithoutDesigner")).isEmpty();
        assertThat(kangaroo.path("designRounds").findValuesAsText("published")).containsOnly("true").hasSize(4);
        assertThat(kangaroo.path("developerRounds").findValuesAsText("phase"))
            .containsExactly("FIRST", "SECOND", "THIRD", "RANDOM_MATCHING");
        assertThat(kangaroo.path("withoutProject").toString())
            .isEqualTo("[\"hansung_g11_qa13@university.neordinary.com\","
                + "\"hansung_g11_qa26@university.neordinary.com\"]");
        Map<String, Long> afterLine = tableCounts();

        // when
        JsonNode again = post("/test/seed/projects/starting-line");

        // then
        assertThat(again.path("unchanged").asInt()).as(again.toPrettyString()).isEqualTo(59);
        assertThat(again.path("chapters").findValues("applied")).allMatch(applied -> applied.isEmpty());
        assertThat(tableCounts()).isEqualTo(afterLine);

        // given
        Long roundId = ids("""
            SELECT r.id FROM project_matching_round r JOIN chapter c ON c.id = r.chapter_id
            WHERE c.name = '%s' AND r.type = 'PLAN_DEVELOPER' AND r.phase = 'FIRST'
            """.formatted(QUOKKA)).getFirst();

        // when
        JsonNode summary = get("/test/seed/matching/rounds/" + roundId + "/summary");

        // then
        assertThat(summary.path("round").path("stage").asText()).isEqualTo("BEFORE_START");
        assertThat(summary.path("projects")).hasSize(15 + 2);
        assertThat(summary.path("projects").findValuesAsText("qaProject")).filteredOn("true"::equals).hasSize(2);
        assertThat(summary.path("parts").findValuesAsText("eligible")).containsExactly("61", "34");
        assertThat(summary.path("parts").findValuesAsText("applied")).containsOnly("0");
        assertThat(summary.path("qaReserved")).hasSize(6);
        assertThat(summary.path("projectsWithoutApplicants")).hasSize(17);
        assertThat(postStatus("/test/seed/matching/rounds/" + roundId + "/bot-applications")).isEqualTo(409);
        assertThat(postStatus("/test/seed/matching/rounds/" + roundId + "/bot-applications",
            "{\"excludeMemberIds\": [null]}")).isEqualTo(400);
        assertThat(postStatus("/test/seed/matching/rounds/" + roundId + "/bot-decisions",
            "{\"excludeProjectIds\": [null]}")).isEqualTo(400);

        // given
        moveRound(roundId, "starts_at = now() - interval '1 minute'");

        // when
        JsonNode applied = post("/test/seed/matching/rounds/" + roundId + "/bot-applications");

        // then
        int pool = 61 + 34 - 6;
        int expectedApplicants = Math.round(0.8f * pool);
        assertThat(applied.path("failed").size()).as(applied.path("failed").toString()).isZero();
        assertThat(applied.path("outcome").asText()).isEqualTo("APPLIED");
        assertThat(applied.path("processed").asInt()).isEqualTo(expectedApplicants);
        JsonNode afterApply = applied.path("summary");
        assertThat(sum(afterApply.path("parts").findValuesAsText("applied"))).isEqualTo(expectedApplicants);
        assertThat(sum(afterApply.path("projects").findValuesAsText("appliedBot"))).isEqualTo(expectedApplicants);
        assertThat(afterApply.path("qaReserved").findValuesAsText("applicationStatus")).containsOnly("null");
        assertThat(count("""
            SELECT count(*) FROM project_application WHERE applied_matching_round_id = %d AND status = 'SUBMITTED'
            """.formatted(roundId))).isEqualTo(expectedApplicants);
        Map<String, Long> afterBotApply = tableCounts();

        // when
        JsonNode applyAgain = post("/test/seed/matching/rounds/" + roundId + "/bot-applications");

        // then
        assertThat(applyAgain.path("outcome").asText()).as(applyAgain.toPrettyString()).isEqualTo("UNCHANGED");
        assertThat(applyAgain.path("skipped").path("ALREADY_APPLIED").asInt()).isEqualTo(expectedApplicants);
        assertThat(tableCounts()).isEqualTo(afterBotApply);
        assertThat(postStatus("/test/seed/matching/rounds/" + roundId + "/bot-decisions")).isEqualTo(409);

        // given
        moveRound(roundId, "ends_at = now() - interval '1 second'");
        assertThat(postStatus("/test/seed/matching/rounds/" + roundId + "/bot-applications")).isEqualTo(409);

        // when
        JsonNode decided = post("/test/seed/matching/rounds/" + roundId + "/bot-decisions");

        // then
        assertThat(decided.path("failed").size()).as(decided.path("failed").toString()).isZero();
        assertThat(decided.path("outcome").asText()).isEqualTo("APPLIED");
        assertThat(decided.path("skipped").path("QA_PROJECT").asInt()).isEqualTo(2);
        JsonNode afterDecide = decided.path("summary");
        assertThat(afterDecide.path("round").path("stage").asText()).isEqualTo("DECISION_WINDOW");
        int approved = 0;
        for (JsonNode project : afterDecide.path("projects")) {
            for (JsonNode part : project.path("parts")) {
                int decidedCount = part.path("approved").asInt() + part.path("rejected").asInt();
                int appliedCount = part.path("appliedBot").asInt() + part.path("appliedQa").asInt();
                assertThat(part.path("approved").asInt()).isLessThanOrEqualTo(part.path("quota").asInt());
                assertThat(decidedCount + part.path("undecided").asInt()).isEqualTo(appliedCount);
                if (project.path("qaProject").asBoolean()) {
                    assertThat(decidedCount).as("QA 프로젝트는 봇이 결정하지 않는다").isZero();
                }
                approved += part.path("approved").asInt();
            }
        }
        assertThat(approved).isPositive();
        assertThat(decided.path("processed").asInt()).isEqualTo(approved + sum(
            afterDecide.path("projects").findValuesAsText("rejected")));
        Map<String, Long> afterBotDecide = tableCounts();

        // when
        JsonNode decideAgain = post("/test/seed/matching/rounds/" + roundId + "/bot-decisions");

        // then
        assertThat(decideAgain.path("outcome").asText()).as(decideAgain.toPrettyString()).isEqualTo("UNCHANGED");
        assertThat(decideAgain.path("summary").path("projects")).isEqualTo(afterDecide.path("projects"));
        assertThat(tableCounts()).isEqualTo(afterBotDecide);
    }

    private void moveRound(Long roundId, String assignment) {
        transactionTemplate.executeWithoutResult(status -> entityManager
            .createNativeQuery("UPDATE project_matching_round SET " + assignment + " WHERE id = " + roundId)
            .executeUpdate());
    }

    private int postStatus(String path) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.post(path)).andReturn().getResponse().getStatus();
    }

    private int postStatus(String path, String json) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.post(path).contentType(MediaType.APPLICATION_JSON).content(json))
            .andReturn().getResponse().getStatus();
    }

    private static int sum(List<String> values) {
        return values.stream().mapToInt(Integer::parseInt).sum();
    }

    private JsonNode get(String path) throws Exception {
        String response = mockMvc.perform(MockMvcRequestBuilders.get(path))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("result");
    }

    @SuppressWarnings("unchecked")
    private List<Long> ids(String sql) {
        List<Object> rows = entityManager.createNativeQuery(sql).getResultList();
        return rows.stream().map(row -> ((Number) row).longValue()).toList();
    }

    private JsonNode post(String path) throws Exception {
        String response = mockMvc.perform(MockMvcRequestBuilders.post(path))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("result");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Long> countByChapterAndStatus() {
        Map<String, Long> counts = new LinkedHashMap<>();
        List<Object[]> rows = entityManager.createNativeQuery("""
            SELECT c.name, p.status, count(*) FROM project p JOIN chapter c ON c.id = p.chapter_id
            GROUP BY c.name, p.status
            """).getResultList();
        rows.forEach(row -> counts.put(row[0] + ":" + row[1], ((Number) row[2]).longValue()));
        return counts;
    }

    private Map<String, Long> tableCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        PROJECT_TABLES.forEach(table -> counts.put(table, count("SELECT count(*) FROM " + table)));
        return counts;
    }

    private long count(String sql) {
        return ((Number) entityManager.createNativeQuery(sql).getSingleResult()).longValue();
    }
}
