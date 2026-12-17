package com.umc.product.recruiting.application.port.in.query.dto;

import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;

public record RecruitingSchoolV2Info(SchoolDetailInfo school, long memberCount, boolean canEdit) {
}
