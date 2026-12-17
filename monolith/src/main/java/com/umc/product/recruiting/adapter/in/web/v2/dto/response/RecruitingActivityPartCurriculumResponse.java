package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.umc.product.recruiting.application.port.in.query.GetRecruitingActivityPartCurriculumUseCase.Info;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo.WorkbookInfo;

public record RecruitingActivityPartCurriculumResponse(Long partId, String partName, String revision, Instant updatedAt,
                                                       boolean canEdit,
                                                       ActivityPartCurriculumPublicationResponse currentPublication,
                                                       ActivityPartCurriculumPublicationResponse pendingPublication,
                                                       List<CurriculumResponse> curriculums) {

    public static RecruitingActivityPartCurriculumResponse from(Info info) {
        var draft = info.curriculum();
        return new RecruitingActivityPartCurriculumResponse(info.part().partId(), info.part().name(), draft.revision(),
            draft.updatedAt(), info.canEdit(),
            info.currentPublication() == null ? null : ActivityPartCurriculumPublicationResponse.from(info.currentPublication()),
            info.pendingPublication() == null ? null : ActivityPartCurriculumPublicationResponse.from(info.pendingPublication()),
            draft.curriculums().stream().map(curriculum -> new CurriculumResponse(
                curriculum.curriculumId(), curriculum.title(), curriculum.workbooks().size(),
                curriculum.workbooks().stream().mapToInt(workbook -> workbook.missions().size()).sum(),
                curriculum.workbooks())).toList());
    }

    public record CurriculumResponse(UUID curriculumId, String title, int workbookCount, int missionCount,
                                     List<WorkbookInfo> workbooks) {
    }
}
