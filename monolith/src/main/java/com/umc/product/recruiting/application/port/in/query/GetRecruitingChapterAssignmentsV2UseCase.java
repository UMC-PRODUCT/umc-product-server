package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterAssignmentsInfo;

public interface GetRecruitingChapterAssignmentsV2UseCase {

    ChapterAssignmentsInfo getByGisuId(Long memberId, Long gisuId, Long challengerRoleId);
}
