package com.umc.product.recruiting.application.port.out;

import java.util.List;
import java.util.Optional;

import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationFormStatus;

public interface LoadRecruitingApplicationFormPort {

    Optional<RecruitingApplicationForm> findById(Long id);

    RecruitingApplicationForm getById(Long id);

    RecruitingApplicationForm getByIdForUpdate(Long id);

    Optional<RecruitingApplicationForm> findByRoundId(Long roundId);

    Optional<RecruitingApplicationForm> findByFormId(Long formId);

    boolean existsByFormIdAndSeasonId(Long formId, Long seasonId);

    List<RecruitingApplicationForm> listByRoundIdsAndStatus(
        List<Long> roundIds,
        RecruitingApplicationFormStatus status
    );

    /**
     * 삭제되지 않은 회차의 지원 양식을 회차·시즌과 함께 한 번에 읽는다.
     */
    Optional<RecruitingApplicationForm> findActiveByRoundId(Long roundId);

    /**
     * 시즌에서 삭제되지 않은 회차의 지원 양식을 회차·시즌과 함께 읽는다. 양식이 없는 회차는 빠진다.
     */
    List<RecruitingApplicationForm> listActiveBySeasonId(Long seasonId);

    /**
     * 기수의 모든 시즌(학교)에서 삭제되지 않은 회차의 지원 양식을 회차·시즌과 함께 한 번에 읽는다. 순서는 정하지 않는다.
     */
    List<RecruitingApplicationForm> listActiveByGisuId(Long gisuId);
}
