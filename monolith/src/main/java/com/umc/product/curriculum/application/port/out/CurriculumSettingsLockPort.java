package com.umc.product.curriculum.application.port.out;

import com.umc.product.common.domain.enums.ChallengerPart;

public interface CurriculumSettingsLockPort {

    void lock(Long gisuId, ChallengerPart part);
}
