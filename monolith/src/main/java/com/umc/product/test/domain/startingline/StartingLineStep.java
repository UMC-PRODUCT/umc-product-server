package com.umc.product.test.domain.startingline;

import java.util.Optional;

import com.umc.product.project.domain.enums.ProjectStatus;

/** PO 한 명의 프로젝트를 초안에서 공개까지 끌고 가는 단계. */
public enum StartingLineStep {
    CREATE_DRAFT,
    UPDATE_INFO,
    UPSERT_FORM,
    SUBMIT,
    SET_QUOTAS,
    PUBLISH;

    /**
     * 지금 상태에서 공개까지 다음에 실행할 단계. 공개됐거나 출발선이 다루지 않는 상태면 비어 있다.
     *
     * @param current 이 기수에 PO 프로젝트가 없으면 null
     */
    public static Optional<StartingLineStep> next(OwnedProject current, ProjectQuota quota) {
        if (current == null) {
            return Optional.of(CREATE_DRAFT);
        }
        if (current.status() == ProjectStatus.DRAFT) {
            if (!current.hasName()) {
                return Optional.of(UPDATE_INFO);
            }
            return Optional.of(current.hasForm() ? SUBMIT : UPSERT_FORM);
        }
        if (current.status() != ProjectStatus.PENDING_REVIEW) {
            return Optional.empty();
        }
        return Optional.of(current.quotas().equals(quota.entries()) ? PUBLISH : SET_QUOTAS);
    }
}
