package com.umc.product.curriculum.application.port.out;

import java.util.List;

import com.umc.product.common.domain.enums.ChallengerPart;

public interface CurriculumSettingsLockPort {

    void lockActivityPart(Long gisuId, Long partId);

    void lockActivityPartsByCurriculumIds(List<Long> curriculumIds);

    void lockActivityPartsByWeekIds(List<Long> weekIds);

    void lockActivityPartsByWorkbookIds(List<Long> workbookIds);

    void lockActivityPartByMissionId(Long missionId);

    void lock(Long gisuId, ChallengerPart part);
}
