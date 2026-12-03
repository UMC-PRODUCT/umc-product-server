package com.umc.product.recruiting.application.port.in.query;

import org.springframework.data.domain.Page;

import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;

public interface RecruitingSchoolV2QueryUseCase {

    Page<SchoolDetailInfo> search(Long memberId, Long gisuId, String keyword, SchoolSort sort, int page, int size);

    SchoolDetailInfo getById(Long memberId, Long gisuId, Long schoolId);

    enum SchoolSort {
        NAME_ASC, NAME_DESC
    }
}
