package com.umc.product.recruiting.application.port.out;

import java.util.Set;

public interface RecruitingSettingsInitializerPort {

    void save(Long gisuId, Long memberId);

    Set<Long> listInactiveGisuIds(Long memberId);

    boolean ownsInactiveGisu(Long memberId, Long gisuId);
}
