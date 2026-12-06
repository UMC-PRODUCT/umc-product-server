package com.umc.product.support.fixture;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ProjectMatchingPopulationFixture {
    private final JdbcTemplate jdbc;

    public ProjectMatchingPopulationFixture(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** QA 계정 준비 직후의 명단을 테스트용 확정 인원으로 저장한다. 이후 가입·이동으로 갱신하지 않는다. */
    public void 리허설_확정인원() {
        jdbc.update("""
            INSERT INTO project_matching_population(gisu_id, chapter_id, part, participant_count)
            SELECT c.gisu_id, c.id, parts.part, count(DISTINCT population.member_id)
            FROM chapter c
            CROSS JOIN (VALUES ('PLAN'), ('DESIGN'), ('WEB_PRODUCT_ENGINEER'),
                               ('MOBILE_PRODUCT_ENGINEER')) AS parts(part)
            LEFT JOIN (
                SELECT ch.gisu_id, COALESCE(t.to_chapter_id, home.id) AS chapter_id, ch.part, ch.member_id
                FROM challenger ch
                JOIN member m ON m.id=ch.member_id
                JOIN chapter_school cs ON cs.school_id=m.school_id
                JOIN chapter home ON home.id=cs.chapter_id AND home.gisu_id=ch.gisu_id
                LEFT JOIN project_matching_chapter_transfer t
                    ON t.member_id=ch.member_id AND t.gisu_id=ch.gisu_id AND t.released_at IS NULL
                WHERE ch.status='ACTIVE'
            ) population ON population.gisu_id=c.gisu_id AND population.chapter_id=c.id
                AND population.part=parts.part
            GROUP BY c.gisu_id, c.id, parts.part
            ON CONFLICT (gisu_id, chapter_id, part) DO NOTHING
            """);
    }
}
