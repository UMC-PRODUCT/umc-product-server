package com.umc.product.curriculum.application.port.out;

import java.util.List;
import java.util.Optional;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumProjection;
import com.umc.product.curriculum.domain.Curriculum;

public interface LoadCurriculumPort {

    List<Curriculum> listByGisuId(Long gisuId);

    List<Curriculum> listByActivityPart(Long gisuId, Long partId);

    Optional<Curriculum> findById(Long id);

    Optional<CurriculumProjection> findByGisuIdAndPart(Long gisuId, ChallengerPart part);

    CurriculumProjection getByGisuIdAndPart(Long gisuId, ChallengerPart part);

    boolean existsByGisuIdAndPart(Long gisuId, ChallengerPart part);
}
