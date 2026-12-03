package com.umc.product.test.domain.startingline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.project.domain.enums.ProjectStatus;

@DisplayName("출발선 프로젝트 다음 단계")
class StartingLineStepTest {

    private static final ProjectQuota QUOTA = new ProjectQuota(ChallengerPart.WEB_PRODUCT_ENGINEER, 4);

    @Test
    @DisplayName("프로젝트가 없으면 초안부터, 초안은 정보 → 지원 폼 → 제출 순서로 남은 단계부터 이어 간다")
    void draftResumesFromMissingStep() {
        OwnedProject draft = OwnedProject.newDraft(1L, 10L);

        assertThat(StartingLineStep.next(null, QUOTA)).contains(StartingLineStep.CREATE_DRAFT);
        assertThat(StartingLineStep.next(draft, QUOTA)).contains(StartingLineStep.UPDATE_INFO);
        assertThat(StartingLineStep.next(draft.withName(), QUOTA)).contains(StartingLineStep.UPSERT_FORM);
        assertThat(StartingLineStep.next(draft.withName().withForm(), QUOTA)).contains(StartingLineStep.SUBMIT);
    }

    @Test
    @DisplayName("승인 대기 프로젝트는 디자인 1명과 개발 TO가 다를 때만 TO를 넣고 공개한다")
    void pendingReviewSetsQuotasThenPublishes() {
        OwnedProject pending = OwnedProject.newDraft(1L, 10L).withName().withForm()
            .withStatus(ProjectStatus.PENDING_REVIEW);

        assertThat(StartingLineStep.next(pending, QUOTA)).contains(StartingLineStep.SET_QUOTAS);
        assertThat(StartingLineStep.next(pending.withQuotas(Map.of(ChallengerPart.WEB_PRODUCT_ENGINEER, 4)), QUOTA))
            .contains(StartingLineStep.SET_QUOTAS);
        OwnedProject withQuotas = pending.withQuotas(
            Map.of(ChallengerPart.DESIGN, 1, ChallengerPart.WEB_PRODUCT_ENGINEER, 4));
        assertThat(StartingLineStep.next(withQuotas, QUOTA)).contains(StartingLineStep.PUBLISH);
    }

    @Test
    @DisplayName("이미 공개된 프로젝트는 건드리지 않는다")
    void inProgressIsDone() {
        OwnedProject published = OwnedProject.newDraft(1L, 10L).withStatus(ProjectStatus.IN_PROGRESS);

        assertThat(StartingLineStep.next(published, QUOTA)).isEmpty();
    }
}
