package com.umc.product.project.application.service.policy;

import java.util.List;

import org.springframework.stereotype.Component;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.project.application.service.query.ProjectQuotaManagementDataLoader;
import com.umc.product.project.domain.exception.ProjectDomainException;
import com.umc.product.project.domain.exception.ProjectErrorCode;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ProjectQuotaCapacityPolicy {
    private static final List<ChallengerPart> PARTS = List.of(ChallengerPart.PLAN, ChallengerPart.DESIGN,
        ChallengerPart.WEB_PRODUCT_ENGINEER, ChallengerPart.MOBILE_PRODUCT_ENGINEER);
    private final ProjectQuotaManagementDataLoader dataLoader;

    /** 기수 잠금을 잡은 트랜잭션에서 일괄 변경을 모두 적용한 뒤 호출한다. */
    public void validate(Long gisuId, Long chapterId) {
        var snapshot = dataLoader.loadApproved(gisuId, chapterId);
        var allocated = snapshot.allocated(snapshot.projects());
        for (ChallengerPart part : PARTS) {
            if (!snapshot.population().containsKey(part)) {
                throw new ProjectDomainException(ProjectErrorCode.PROJECT_MATCHING_POPULATION_NOT_CONFIGURED,
                    part.getDisplayName() + ": 중앙 확정 참여 인원을 먼저 등록해주세요.");
            }
            if (allocated.getOrDefault(part, 0L) > snapshot.population().get(part)) {
                throw new ProjectDomainException(ProjectErrorCode.PROJECT_PART_QUOTA_CAPACITY_EXCEEDED,
                    part.getDisplayName() + ": 지부 전체 TO가 중앙 확정 참여 인원을 초과해요.");
            }
        }
    }
}
