package com.umc.product.organization.application.port.in.query;

import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterAssignmentsInfo;

public interface GetChapterAssignmentsUseCase {

    ChapterAssignmentsInfo getByGisuId(Long gisuId);
}
