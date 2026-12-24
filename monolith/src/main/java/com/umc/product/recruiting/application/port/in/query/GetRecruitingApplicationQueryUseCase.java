package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingStatusSummaryInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingStatusSummaryQuery;

public interface GetRecruitingApplicationQueryUseCase {

    RecruitingStatusSummaryInfo getStatusSummary(RecruitingStatusSummaryQuery query);

    boolean isRoundBelongsToSeason(Long roundId, Long seasonId);

    boolean isApplicationBelongsToSeason(Long applicationId, Long seasonId);
}
