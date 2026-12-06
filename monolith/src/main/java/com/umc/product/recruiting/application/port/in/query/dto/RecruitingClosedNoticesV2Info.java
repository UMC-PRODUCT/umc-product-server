package com.umc.product.recruiting.application.port.in.query.dto;

import java.util.List;

import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

/**
 * @param generation 오늘 날짜의 기수. 기수 사이 공백기면 {@code null}
 * @param notices    마감된 공고. 정규 모집 → 추가 모집 차수 순이며 없으면 빈 목록
 */
public record RecruitingClosedNoticesV2Info(
    Long generation,
    List<RecruitingClosedNoticeV2Info> notices
) {
    public static RecruitingClosedNoticesV2Info withoutGisu() {
        return new RecruitingClosedNoticesV2Info(null, List.of());
    }

    public static RecruitingClosedNoticesV2Info of(GisuInfo gisu, List<RecruitingClosedNoticeV2Info> notices) {
        return new RecruitingClosedNoticesV2Info(gisu.generation(), List.copyOf(notices));
    }
}
