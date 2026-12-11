package com.umc.product.curriculum.adapter.out.persistence;

import java.util.List;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.out.CurriculumSettingsLockPort;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class CurriculumSettingsLockAdapter implements CurriculumSettingsLockPort {

    private static final String ACTIVITY_LOCK_PREFIX = "curriculum-settings:";
    private static final String JOIN_WEEK = "JOIN weekly_curriculum w ON w.curriculum_id = c.id ";
    private static final String JOIN_WORKBOOK = "JOIN original_workbook b ON b.weekly_curriculum_id = w.id ";
    private static final String JOIN_MISSION = "JOIN original_workbook_mission m ON m.original_workbook_id = b.id ";

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void lock(Long gisuId, ChallengerPart part) {
        lock("curriculum-settings:" + gisuId + ":" + part.name());
    }

    @Override
    public void lockActivityPart(Long gisuId, Long partId) {
        lock(ACTIVITY_LOCK_PREFIX + gisuId + ":activity:" + partId);
    }

    @Override
    public void lockActivityPartsByCurriculumIds(List<Long> curriculumIds) {
        lockActivityParts(curriculumIds, "", "c.id");
    }

    @Override
    public void lockActivityPartsByWeekIds(List<Long> weekIds) {
        lockActivityParts(weekIds, JOIN_WEEK, "w.id");
    }

    @Override
    public void lockActivityPartsByWorkbookIds(List<Long> workbookIds) {
        lockActivityParts(workbookIds, JOIN_WEEK + JOIN_WORKBOOK, "b.id");
    }

    @Override
    public void lockActivityPartByMissionId(Long missionId) {
        lockActivityParts(List.of(missionId), JOIN_WEEK + JOIN_WORKBOOK + JOIN_MISSION, "m.id");
    }

    private void lockActivityParts(List<Long> ids, String joins, String idColumn) {
        if (ids.isEmpty()) {
            return;
        }
        // JPA 엔티티를 읽기 전에 잠그고, 여러 파트는 같은 순서로 잠근다.
        String sql = """
            SELECT pg_advisory_xact_lock(hashtextextended(? || lock_keys.suffix, 0))
            FROM (
                SELECT DISTINCT c.gisu_id || ':activity:' || c.activity_part_id AS suffix
                FROM curriculum c
                %s
                WHERE %s = ANY (?) AND c.activity_part_id IS NOT NULL
            ) lock_keys
            ORDER BY lock_keys.suffix
            """.formatted(joins, idColumn);
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            var idArray = connection.createArrayOf("bigint", ids.toArray(Long[]::new));
            try (var statement = connection.prepareStatement(sql)) {
                statement.setString(1, ACTIVITY_LOCK_PREFIX);
                statement.setArray(2, idArray);
                statement.execute();
            } finally {
                idArray.free();
            }
            return null;
        });
    }

    private void lock(String key) {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (var statement = connection.prepareStatement(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                statement.setString(1, key);
                statement.execute();
            }
            return null;
        });
    }
}
