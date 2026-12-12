package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
import java.util.List;

import com.umc.product.recruiting.application.port.in.query.GetRecruitingActivityPartCurriculumUseCase.Info;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo.CurriculumInfo;

public record RecruitingActivityPartCurriculumResponse(Long partId, String partName, String revision, Instant updatedAt,
                                                       boolean canEdit, List<CurriculumInfo> curriculums) {

    public static RecruitingActivityPartCurriculumResponse from(Info info) {
        var draft = info.curriculum();
        return new RecruitingActivityPartCurriculumResponse(info.part().partId(), info.part().name(), draft.revision(),
            draft.updatedAt(), info.canEdit(), draft.curriculums());
    }
}
