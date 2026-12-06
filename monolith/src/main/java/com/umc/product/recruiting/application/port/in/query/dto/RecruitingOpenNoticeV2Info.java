package com.umc.product.recruiting.application.port.in.query.dto;

import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

/**
 * @param generation 오늘 날짜의 기수. 기수 사이 공백기면 {@code null}
 * @param notice     진행 중인 공고. 없으면 {@code null}
 */
public record RecruitingOpenNoticeV2Info(
    Long generation,
    RecruitingNoticeV2Info notice
) {
    public static RecruitingOpenNoticeV2Info withoutGisu() {
        return new RecruitingOpenNoticeV2Info(null, null);
    }

    public static RecruitingOpenNoticeV2Info withoutNotice(GisuInfo gisu) {
        return new RecruitingOpenNoticeV2Info(gisu.generation(), null);
    }

    public static RecruitingOpenNoticeV2Info of(GisuInfo gisu, RecruitingNoticeV2Info notice) {
        return new RecruitingOpenNoticeV2Info(gisu.generation(), notice);
    }
}
