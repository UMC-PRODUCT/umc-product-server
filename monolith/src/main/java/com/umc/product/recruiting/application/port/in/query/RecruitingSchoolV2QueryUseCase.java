package com.umc.product.recruiting.application.port.in.query;

import org.springframework.data.domain.Page;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSchoolV2Info;

public interface RecruitingSchoolV2QueryUseCase {

    Page<RecruitingSchoolV2Info> search(Long memberId, Long gisuId,
                                        Long challengerRoleId, Long chapterId, String keyword,
                                        SchoolSort sort, int page, int size);

    RecruitingSchoolV2Info getById(Long memberId, Long gisuId, Long challengerRoleId, Long schoolId);

    enum SchoolSort {
        NAME_ASC, NAME_DESC, CHAPTER_ASC, CHAPTER_DESC, MEMBER_COUNT_ASC, MEMBER_COUNT_DESC
    }
}
