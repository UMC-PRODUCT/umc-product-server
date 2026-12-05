package com.umc.product.project.application.port.out;

import java.util.Map;

import com.umc.product.common.domain.enums.ChallengerPart;

public interface LoadProjectMatchingPopulationPort {
    Map<ChallengerPart, Long> countsByGisuAndChapter(Long gisuId, Long chapterId);
}
