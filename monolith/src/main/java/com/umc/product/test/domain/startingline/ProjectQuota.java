package com.umc.product.test.domain.startingline;

import java.util.EnumMap;
import java.util.Map;

import com.umc.product.common.domain.enums.ChallengerPart;

public record ProjectQuota(ChallengerPart engineerPart, int engineer) {
    public static final int DESIGN_SEATS = 1;

    public ProjectQuota {
        if (engineerPart != ChallengerPart.WEB_PRODUCT_ENGINEER
            && engineerPart != ChallengerPart.MOBILE_PRODUCT_ENGINEER) {
            throw new IllegalArgumentException("개발 파트는 Web PE 또는 Mobile PE여야 합니다: " + engineerPart);
        }
        if (engineer < 1) {
            throw new IllegalArgumentException("개발 TO가 잘못됐습니다: " + engineer);
        }
    }

    public Map<ChallengerPart, Integer> entries() {
        Map<ChallengerPart, Integer> entries = new EnumMap<>(ChallengerPart.class);
        entries.put(ChallengerPart.DESIGN, DESIGN_SEATS);
        entries.put(engineerPart, engineer);
        return entries;
    }
}
