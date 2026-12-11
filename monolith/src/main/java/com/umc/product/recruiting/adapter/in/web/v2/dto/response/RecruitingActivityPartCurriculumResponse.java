package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.util.List;

import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.WeekInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingActivityPartInfo;

public record RecruitingActivityPartCurriculumResponse(Long partId, String partName, String revision,
                                                       List<CurriculumResponse> curriculums) {
    public static RecruitingActivityPartCurriculumResponse from(RecruitingActivityPartInfo part, PartInfo info) {
        return new RecruitingActivityPartCurriculumResponse(part.partId(), part.name(), info.revision(),
            info.curriculums().stream()
                .map(curriculum -> new CurriculumResponse(curriculum.curriculumId(), curriculum.title(),
                    curriculum.weeks()))
                .toList());
    }

    public record CurriculumResponse(Long curriculumId, String title, List<WeekInfo> weeks) {
    }
}
