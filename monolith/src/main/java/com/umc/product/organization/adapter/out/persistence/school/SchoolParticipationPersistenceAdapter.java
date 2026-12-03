package com.umc.product.organization.adapter.out.persistence.school;

import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.umc.product.organization.application.port.out.SchoolParticipationPort;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class SchoolParticipationPersistenceAdapter implements SchoolParticipationPort {

    private final JdbcClient jdbc;

    @Override
    public Set<Long> listSchoolIds(Long gisuId) {
        return jdbc.sql("SELECT school_id FROM gisu_school_participation WHERE gisu_id = :gisuId")
            .param("gisuId", gisuId).query(Long.class).set();
    }

    @Override
    public boolean participatesInAnotherGisu(Long gisuId, Long schoolId) {
        return jdbc.sql("""
            SELECT EXISTS (SELECT 1 FROM gisu_school_participation
                WHERE school_id = :schoolId AND gisu_id <> :gisuId)
            """).param("gisuId", gisuId).param("schoolId", schoolId).query(Boolean.class).single();
    }

    @Override
    public boolean register(Long gisuId, Long schoolId) {
        return jdbc.sql("""
            INSERT INTO gisu_school_participation (gisu_id, school_id)
            VALUES (:gisuId, :schoolId) ON CONFLICT DO NOTHING
            """).param("gisuId", gisuId).param("schoolId", schoolId).update() == 1;
    }

    @Override
    public boolean remove(Long gisuId, Long schoolId) {
        return jdbc.sql("DELETE FROM gisu_school_participation WHERE gisu_id = :gisuId AND school_id = :schoolId")
            .param("gisuId", gisuId).param("schoolId", schoolId).update() == 1;
    }
}
