package com.umc.product.organization.application.port.in.query;

import java.util.List;

import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;

public interface GetSchoolParticipationUseCase {

    List<SchoolDetailInfo> listByGisu(Long gisuId);

    SchoolDetailInfo getByGisuAndSchool(Long gisuId, Long schoolId);
}
