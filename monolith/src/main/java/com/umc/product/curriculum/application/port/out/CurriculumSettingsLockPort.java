package com.umc.product.curriculum.application.port.out;

import com.umc.product.common.domain.enums.ChallengerPart;

public interface CurriculumSettingsLockPort {

    void lockActivityPart(Long gisuId, Long partId);

    void lock(Long gisuId, ChallengerPart part);
}
