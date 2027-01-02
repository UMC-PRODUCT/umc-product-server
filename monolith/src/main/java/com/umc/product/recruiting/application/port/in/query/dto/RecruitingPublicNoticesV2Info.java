package com.umc.product.recruiting.application.port.in.query.dto;

import java.util.List;

import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

/**
 * @param generation 오늘 날짜의 기수. 기수 사이 공백기면 {@code null}
 * @param notices    이 페이지의 공고 카드
 * @param page       실제로 돌려준 페이지(1부터). 요청이 범위를 넘으면 가장 가까운 페이지다
 * @param totalPages 전체 페이지 수. 공고가 없으면 0이다
 */
public record RecruitingPublicNoticesV2Info(
    Long generation,
    List<RecruitingNoticeCardV2Info> notices,
    int page,
    int totalPages
) {

    public static RecruitingPublicNoticesV2Info withoutGisu() {
        return new RecruitingPublicNoticesV2Info(null, List.of(), 1, 0);
    }

    public static RecruitingPublicNoticesV2Info of(
        GisuInfo gisu,
        List<RecruitingNoticeCardV2Info> notices,
        int page,
        int totalPages
    ) {
        return new RecruitingPublicNoticesV2Info(gisu.generation(), List.copyOf(notices), page, totalPages);
    }
}
