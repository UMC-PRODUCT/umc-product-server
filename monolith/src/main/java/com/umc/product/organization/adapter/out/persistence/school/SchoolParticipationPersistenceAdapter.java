package com.umc.product.organization.adapter.out.persistence.school;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo.SchoolLinkItem;
import com.umc.product.organization.application.port.out.SchoolParticipationPort;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class SchoolParticipationPersistenceAdapter implements SchoolParticipationPort {

    private static final TypeReference<List<SchoolLinkItem>> LINKS_TYPE = new TypeReference<>() { };

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    @Override
    public Set<Long> listSchoolIds(Long gisuId) {
        return jdbc.sql("SELECT school_id FROM gisu_school_participation WHERE gisu_id = :gisuId")
            .param("gisuId", gisuId).query(Long.class).set();
    }

    @Override
    public Map<Long, SchoolSettings> listSettings(Long gisuId, Set<Long> schoolIds) {
        return jdbc.sql("""
            SELECT school_id, school_name, short_name, remark, logo_image_id, logo_overridden, links,
                settings_updated_at, revision
            FROM gisu_school_participation
            WHERE gisu_id = :gisuId AND school_id IN (:schoolIds)
            """).param("gisuId", gisuId).param("schoolIds", schoolIds)
            .query((rs, row) -> Map.entry(rs.getLong("school_id"),
                new SchoolSettings(rs.getString("school_name"), rs.getString("short_name"), rs.getString("remark"),
                    rs.getString("logo_image_id"), rs.getBoolean("logo_overridden"), readLinks(rs.getString("links")),
                    rs.getTimestamp("settings_updated_at") == null ? null
                        : rs.getTimestamp("settings_updated_at").toInstant(),
                    rs.getObject("revision", UUID.class))))
            .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    public boolean updateSettings(Long gisuId, Long schoolId, SchoolSettings settings) {
        return jdbc.sql("""
            UPDATE gisu_school_participation
            SET school_name = COALESCE(:schoolName, school_name),
                short_name = COALESCE(:shortName, short_name),
                remark = COALESCE(:remark, remark),
                logo_image_id = CASE WHEN :logoOverridden THEN :logoImageId ELSE logo_image_id END,
                logo_overridden = logo_overridden OR :logoOverridden,
                links = COALESCE(CAST(:links AS JSONB), links),
                settings_updated_at = CURRENT_TIMESTAMP, revision = gen_random_uuid()
            WHERE gisu_id = :gisuId AND school_id = :schoolId
              AND revision = COALESCE(CAST(:revision AS UUID), revision)
            """).param("gisuId", gisuId).param("schoolId", schoolId)
            .param("schoolName", settings.schoolName()).param("shortName", settings.shortName())
            .param("remark", settings.remark()).param("logoImageId", settings.logoImageId())
            .param("logoOverridden", settings.logoOverridden()).param("links", writeLinks(settings.links()))
            .param("revision", settings.revision()).update() == 1;
    }

    private String writeLinks(List<SchoolLinkItem> links) {
        try {
            return links == null ? null : mapper.writeValueAsString(links);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("기수별 학교 링크를 저장할 수 없습니다.", e);
        }
    }

    private List<SchoolLinkItem> readLinks(String json) {
        try {
            return json == null ? null : mapper.readValue(json, LINKS_TYPE);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("기수별 학교 링크를 읽을 수 없습니다.", e);
        }
    }

    @Override
    public boolean register(Long gisuId, Long schoolId) {
        return jdbc.sql("""
            INSERT INTO gisu_school_participation (gisu_id, school_id)
            VALUES (:gisuId, :schoolId) ON CONFLICT DO NOTHING
            """).param("gisuId", gisuId).param("schoolId", schoolId).update() == 1;
    }

    @Override
    public boolean remove(Long gisuId, Long schoolId, UUID revision) {
        return jdbc.sql("""
            DELETE FROM gisu_school_participation WHERE gisu_id = :gisuId AND school_id = :schoolId
              AND revision = COALESCE(CAST(:revision AS UUID), revision)
            """).param("gisuId", gisuId).param("schoolId", schoolId).param("revision", revision).update() == 1;
    }
}
