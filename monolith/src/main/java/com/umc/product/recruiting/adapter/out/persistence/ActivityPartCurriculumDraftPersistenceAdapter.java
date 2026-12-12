package com.umc.product.recruiting.adapter.out.persistence;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo.CurriculumInfo;
import com.umc.product.recruiting.application.port.out.ActivityPartCurriculumDraftPort;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ActivityPartCurriculumDraftPersistenceAdapter implements ActivityPartCurriculumDraftPort {

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    @Override
    public ActivityPartCurriculumDraftInfo read(Long partId) {
        return jdbc.sql("""
                SELECT revision, updated_at, content
                FROM recruiting_activity_part_curriculum_draft WHERE activity_part_id = :partId
                """).param("partId", partId)
            .query((rs, row) -> new ActivityPartCurriculumDraftInfo(rs.getString("revision"),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(), decode(rs.getString("content"))))
            .optional().orElseGet(ActivityPartCurriculumDraftInfo::empty);
    }

    @Override
    public void lock(Long partId) {
        jdbc.sql("SELECT id FROM recruiting_activity_part WHERE id = :partId FOR UPDATE")
            .param("partId", partId).query(Long.class).optional()
            .orElseThrow(() -> new RecruitingDomainException(RecruitingErrorCode.ACTIVITY_PART_NOT_FOUND));
    }

    @Override
    public void save(Long partId, ActivityPartCurriculumDraftInfo draft) {
        jdbc.sql("""
                INSERT INTO recruiting_activity_part_curriculum_draft(activity_part_id, revision, updated_at, content)
                VALUES (:partId, :revision, :updatedAt, CAST(:content AS jsonb))
                ON CONFLICT (activity_part_id) DO UPDATE SET
                    revision = EXCLUDED.revision, updated_at = EXCLUDED.updated_at, content = EXCLUDED.content
                """).param("partId", partId).param("revision", draft.revision())
            .param("updatedAt", draft.updatedAt().atOffset(ZoneOffset.UTC)).param("content", encode(draft.curriculums()))
            .update();
    }

    private List<CurriculumInfo> decode(String json) {
        try {
            return mapper.readValue(json, new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("저장된 커리큘럼을 읽을 수 없어요.", e);
        }
    }

    private String encode(List<CurriculumInfo> curriculums) {
        try {
            return mapper.writeValueAsString(curriculums);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("커리큘럼을 저장할 수 없어요.", e);
        }
    }
}
