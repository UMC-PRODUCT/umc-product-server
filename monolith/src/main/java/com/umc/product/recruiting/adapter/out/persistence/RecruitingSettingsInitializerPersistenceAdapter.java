package com.umc.product.recruiting.adapter.out.persistence;

import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.umc.product.recruiting.application.port.out.RecruitingSettingsInitializerPort;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class RecruitingSettingsInitializerPersistenceAdapter implements RecruitingSettingsInitializerPort {

    private final JdbcClient jdbc;

    @Override
    public void save(Long gisuId, Long memberId) {
        jdbc.sql("INSERT INTO recruiting_settings_initializer (gisu_id, member_id) VALUES (:gisuId, :memberId)")
            .param("gisuId", gisuId).param("memberId", memberId).update();
    }

    @Override
    public Set<Long> listInactiveGisuIds(Long memberId) {
        return jdbc.sql("""
            SELECT g.id FROM recruiting_settings_initializer i
            JOIN gisu g ON g.id = i.gisu_id
            WHERE i.member_id = :memberId AND g.is_active = false
            """).param("memberId", memberId).query(Long.class).set();
    }

    @Override
    public boolean ownsInactiveGisu(Long memberId, Long gisuId) {
        return jdbc.sql("""
            SELECT EXISTS (
                SELECT 1 FROM recruiting_settings_initializer i
                JOIN gisu g ON g.id = i.gisu_id
                WHERE i.member_id = :memberId AND g.id = :gisuId AND g.is_active = false
            )
            """).param("memberId", memberId).param("gisuId", gisuId).query(Boolean.class).single();
    }
}
