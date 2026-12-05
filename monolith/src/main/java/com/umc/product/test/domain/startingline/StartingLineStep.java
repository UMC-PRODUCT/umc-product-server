package com.umc.product.test.domain.startingline;

import java.util.Optional;

import com.umc.product.project.domain.enums.ProjectStatus;

public enum StartingLineStep {
    CREATE_DRAFT,
    UPDATE_INFO,
    UPSERT_FORM,
    SUBMIT,
    SET_QUOTAS,
    PUBLISH;

    /**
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
