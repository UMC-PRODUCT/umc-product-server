package com.umc.product.recruiting.domain;

import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.APPLICANT_MEMBER_ID;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.application;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.publishedNotice;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;

@DisplayName("내 지원서에 보이는 지원서")
class RecruitingApplicationShownToApplicantTest {

    private static final Long SCHOOL_ID = 10L;
    private static final Long OTHER_MEMBER_ID = 8L;

    static Stream<Arguments> shownCases() {
        return Stream.of(
            Arguments.of("본인이 제출한 지원서(최종 불합격)", APPLICANT_MEMBER_ID, RecruitingApplicationStatus.FINAL_FAILED,
                false, true),
            Arguments.of("다른 회원의 지원서", OTHER_MEMBER_ID, RecruitingApplicationStatus.SUBMITTED, false, false),
            Arguments.of("본인 작성 중 지원서", APPLICANT_MEMBER_ID, RecruitingApplicationStatus.DRAFT, false, false),
            Arguments.of("본인 철회 지원서", APPLICANT_MEMBER_ID, RecruitingApplicationStatus.CANCELLED, false, false),
            Arguments.of("지워진 회차의 본인 지원서", APPLICANT_MEMBER_ID, RecruitingApplicationStatus.SUBMITTED, true, false)
        );
    }

    @ParameterizedTest(name = "{0} → {4}")
    @MethodSource("shownCases")
    @DisplayName("본인이 제출했고 회차가 살아 있는 지원서만 보인다")
    void showsOnlyOwnSubmittedApplicationOfLiveRound(
        String description,
        Long requesterMemberId,
        RecruitingApplicationStatus status,
        boolean roundDeleted,
        boolean expected
    ) {
        // given
        RecruitingApplication application = application(1L, publishedNotice(1L, SCHOOL_ID), status);
        if (roundDeleted) {
            application.getRound().delete(Instant.parse("2026-09-01T00:00:00Z"));
        }

        // when & then
        assertThat(application.isShownToApplicant(requesterMemberId)).isEqualTo(expected);
    }

    @Test
    @DisplayName("제출 시각이 늦은 것 먼저, 같으면 ID가 큰 것 먼저, 제출 시각이 없으면 맨 뒤로 정렬한다")
    void sortsNewestSubmittedFirst() {
        // given
        RecruitingApplicationForm notice = publishedNotice(1L, SCHOOL_ID);
        RecruitingApplication noSubmittedAt = submittedAt(5L, notice, null);
        RecruitingApplication older = submittedAt(4L, notice, "2026-08-02T00:00:00Z");
        RecruitingApplication sameTimeSmallId = submittedAt(2L, notice, "2026-08-03T00:00:00Z");
        RecruitingApplication sameTimeLargeId = submittedAt(3L, notice, "2026-08-03T00:00:00Z");
        List<RecruitingApplication> applications = new ArrayList<>(
            List.of(noSubmittedAt, older, sameTimeSmallId, sameTimeLargeId));

        // when
        applications.sort(RecruitingApplication.NEWEST_SUBMITTED_FIRST);

        // then
        assertThat(applications).extracting(RecruitingApplication::getId).containsExactly(3L, 2L, 4L, 5L);
    }

    @Test
    @DisplayName("form 응답 ID·폼 ID·응답자가 모두 지원서와 같아야 이 지원서의 응답이다")
    void answeredByRequiresSameResponseFormAndRespondent() {
        // given
        RecruitingApplication application = application(1L, publishedNotice(1L, SCHOOL_ID),
            RecruitingApplicationStatus.SUBMITTED);
        Long responseId = application.getFormResponseId();
        Long formId = application.getApplicationForm().getFormId();

        // when & then
        assertThat(application.isAnsweredBy(responseId, formId, APPLICANT_MEMBER_ID)).isTrue();
        assertThat(application.isAnsweredBy(responseId + 1, formId, APPLICANT_MEMBER_ID)).isFalse();
        assertThat(application.isAnsweredBy(responseId, formId + 1, APPLICANT_MEMBER_ID)).isFalse();
        assertThat(application.isAnsweredBy(responseId, formId, OTHER_MEMBER_ID)).isFalse();
    }

    private static RecruitingApplication submittedAt(Long id, RecruitingApplicationForm notice, String submittedAt) {
        RecruitingApplication application = application(id, notice, RecruitingApplicationStatus.SUBMITTED);
        Instant value = submittedAt == null ? null : Instant.parse(submittedAt);
        ReflectionTestUtils.setField(application, "submittedAt", value);
        return application;
    }
}
