package com.umc.product.organization.application.port.in.query.dto.chapter;

import java.util.List;

import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterWithSchoolsInfo.SchoolInfo;

public record ChapterAssignmentsInfo(String revision, List<ChapterWithSchoolsInfo> chapters,
                                     List<SchoolInfo> unassignedSchools) {
}
