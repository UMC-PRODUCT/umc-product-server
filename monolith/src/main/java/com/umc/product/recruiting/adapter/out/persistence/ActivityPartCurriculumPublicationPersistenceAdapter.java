package com.umc.product.recruiting.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumPublicationInfo;
import com.umc.product.recruiting.application.port.out.ActivityPartCurriculumPublicationPort;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ActivityPartCurriculumPublicationPersistenceAdapter implements ActivityPartCurriculumPublicationPort {

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    @Override
    public Optional<ActivityPartCurriculumPublicationInfo> findByRevision(Long partId, String revision) {
        return jdbc.sql("""
                SELECT snapshot, requested_at, effective_at FROM recruiting_activity_part_curriculum_publication
                WHERE activity_part_id = :partId AND revision = :revision
                """).param("partId", partId).param("revision", revision).query(this::map).optional();
    }

    @Override
    public List<ActivityPartCurriculumPublicationInfo> listCurrentAndPending(Long partId, Instant now) {
        return jdbc.sql("""
                SELECT DISTINCT ON (effective) snapshot, requested_at, effective_at
                FROM (
                    SELECT id, snapshot, requested_at, effective_at, effective_at <= :now AS effective
                    FROM recruiting_activity_part_curriculum_publication WHERE activity_part_id = :partId
                ) versions
                ORDER BY effective, effective_at DESC, id DESC
                """).param("partId", partId).param("now", now.atOffset(ZoneOffset.UTC)).query(this::map).list();
    }

    @Override
    public void save(Long partId, ActivityPartCurriculumPublicationInfo publication) {
        jdbc.sql("""
                INSERT INTO recruiting_activity_part_curriculum_publication
                    (activity_part_id, revision, snapshot, requested_at, effective_at)
                VALUES (:partId, :revision, CAST(:snapshot AS jsonb), :requestedAt, :effectiveAt)
                """).param("partId", partId).param("revision", publication.snapshot().revision())
            .param("snapshot", encode(publication.snapshot()))
            .param("requestedAt", publication.requestedAt().atOffset(ZoneOffset.UTC))
            .param("effectiveAt", publication.effectiveAt().atOffset(ZoneOffset.UTC)).update();
    }

    private ActivityPartCurriculumPublicationInfo map(ResultSet rs, int row) throws SQLException {
        try {
            return new ActivityPartCurriculumPublicationInfo(
                mapper.readValue(rs.getString("snapshot"), ActivityPartCurriculumDraftInfo.class),
                rs.getObject("requested_at", OffsetDateTime.class).toInstant(),
                rs.getObject("effective_at", OffsetDateTime.class).toInstant());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("게시 버전을 읽을 수 없어요.", e);
        }
    }

    private String encode(ActivityPartCurriculumDraftInfo snapshot) {
        try {
            return mapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("게시 버전을 저장할 수 없어요.", e);
        }
    }
}
