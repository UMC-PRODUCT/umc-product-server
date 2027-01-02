package com.umc.product.recruiting.adapter.out.persistence;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingActivityPartInfo;
import com.umc.product.recruiting.application.port.out.RecruitingActivityPartPort;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RecruitingActivityPartPersistenceAdapter implements RecruitingActivityPartPort {

    private final JdbcClient jdbc;

    @Override
    public void saveAll(Long gisuId, List<String> names) {
        if (names.isEmpty()) {
            return;
        }
        int nextOrder = jdbc.sql("""
            SELECT COALESCE(MAX(sort_order), -1) + 1 FROM recruiting_activity_part WHERE gisu_id = :gisuId
            """).param("gisuId", gisuId).query(Integer.class).single();
        for (int index = 0; index < names.size(); index++) {
            jdbc.sql("""
                INSERT INTO recruiting_activity_part (gisu_id, name, sort_order)
                VALUES (:gisuId, :name, :sortOrder)
                """).param("gisuId", gisuId).param("name", names.get(index)).param("sortOrder", nextOrder + index).update();
        }
    }

    @Override
    public List<RecruitingActivityPartInfo> listByGisuId(Long gisuId) {
        return jdbc.sql("""
            SELECT id, name FROM recruiting_activity_part WHERE gisu_id = :gisuId ORDER BY sort_order
            """).param("gisuId", gisuId)
            .query((rs, row) -> new RecruitingActivityPartInfo(rs.getLong("id"), rs.getString("name"))).list();
    }

    @Override
    public List<RecruitingActivityPartInfo> listByGisuIdForUpdate(Long gisuId) {
        return jdbc.sql("""
            SELECT id, name FROM recruiting_activity_part
            WHERE gisu_id = :gisuId ORDER BY id FOR UPDATE
            """).param("gisuId", gisuId)
            .query((rs, row) -> new RecruitingActivityPartInfo(rs.getLong("id"), rs.getString("name"))).list();
    }

    @Override
    public void deleteByGisuIdAndIds(Long gisuId, List<Long> partIds) {
        jdbc.sql("""
            DELETE FROM recruiting_activity_part WHERE gisu_id = :gisuId AND id IN (:partIds)
            """).param("gisuId", gisuId).param("partIds", partIds).update();
    }

    @Override
    public void renameAll(Long gisuId, Map<Long, String> names) {
        // 바뀌는 이름을 잠시 비워야 같은 기수의 두 파트가 이름을 맞바꿀 수 있다.
        String temporaryPrefix = UUID.randomUUID().toString() + "-";
        names.keySet().forEach(partId -> rename(gisuId, partId, temporaryPrefix + partId));
        names.forEach((partId, name) -> rename(gisuId, partId, name));
    }

    private void rename(Long gisuId, Long partId, String name) {
        jdbc.sql("""
            UPDATE recruiting_activity_part SET name = :name
            WHERE gisu_id = :gisuId AND id = :partId
            """).param("name", name).param("gisuId", gisuId).param("partId", partId).update();
    }

    @Override
    public Optional<RecruitingActivityPartInfo> findByGisuIdAndPartId(Long gisuId, Long partId) {
        return jdbc.sql("""
            SELECT id, name FROM recruiting_activity_part WHERE gisu_id = :gisuId AND id = :partId
            """).param("gisuId", gisuId).param("partId", partId)
            .query((rs, row) -> new RecruitingActivityPartInfo(rs.getLong("id"), rs.getString("name"))).optional();
    }
}
