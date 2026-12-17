package com.umc.product.recruiting.application.service.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.form.application.port.in.query.GetFormResponseUseCase;
import com.umc.product.form.application.port.in.query.dto.AnswerInfo;
import com.umc.product.form.application.port.in.query.dto.FormResponseWithAnswersInfo;
import com.umc.product.form.domain.enums.FormResponseStatus;
import com.umc.product.form.domain.enums.QuestionType;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingInterviewAvailabilityInfo;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationPort;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationFixtures;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

@ExtendWith(MockitoExtension.class)
@DisplayName("지원서 면접 가능 시간 조회")
class RecruitingApplicationInterviewAvailabilityQueryServiceTest {

    private static final Instant EARLY = Instant.parse("2026-08-11T00:00:00Z");
    private static final Instant LATE = Instant.parse("2026-08-11T05:30:00Z");

    @Mock
    LoadRecruitingApplicationPort loadApplicationPort;
    @Mock
    GetFormResponseUseCase getFormResponseUseCase;

    @InjectMocks
    RecruitingApplicationInterviewAvailabilityQueryService service;

    @Test
    @DisplayName("SCHEDULE 답의 시각만 모아 같은 시각은 한 번만, 오름차순으로 돌려준다")
    void collectsOnlyScheduleAnswerTimesInOrder() {
        // given
        RecruitingApplication application = RecruitingApplicationFixtures.application(
            11L,
            RecruitingApplicationFixtures.publishedNotice(1L, 10L),
            RecruitingApplicationStatus.SUBMITTED
        );
        given(loadApplicationPort.findById(11L)).willReturn(Optional.of(application));
        given(getFormResponseUseCase.findResponseWithAnswers(application.getFormResponseId()))
            .willReturn(Optional.of(response(List.of(
                answer(QuestionType.SCHEDULE, Set.of(LATE, EARLY)),
                answer(QuestionType.SCHEDULE, Set.of(EARLY)),
                answer(QuestionType.SHORT_TEXT, Set.of(Instant.parse("2026-08-01T00:00:00Z")))
            ))));

        // when
        RecruitingInterviewAvailabilityInfo result = service.getByApplicationId(11L);

        // then
        assertThat(result.applicationId()).isEqualTo(11L);
        assertThat(result.roundId()).isEqualTo(1L);
        assertThat(result.availableTimes()).containsExactly(EARLY, LATE);
    }

    @Test
    @DisplayName("철회한 지원서는 제출한 지원서가 아니므로 404 RECRUITING-0004다")
    void cancelledApplicationIsNotFound() {
        // given
        RecruitingApplication cancelled = RecruitingApplicationFixtures.application(
            11L,
            RecruitingApplicationFixtures.publishedNotice(1L, 10L),
            RecruitingApplicationStatus.CANCELLED
        );
        given(loadApplicationPort.findById(11L)).willReturn(Optional.of(cancelled));

        // when & then
        assertThatThrownBy(() -> service.getByApplicationId(11L))
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_NOT_FOUND);
    }

    private static FormResponseWithAnswersInfo response(List<AnswerInfo> answers) {
        return new FormResponseWithAnswersInfo(
            300L,
            100L,
            RecruitingApplicationFixtures.APPLICANT_MEMBER_ID,
            FormResponseStatus.SUBMITTED,
            null,
            null,
            null,
            null,
            null,
            answers
        );
    }

    private static AnswerInfo answer(QuestionType type, Set<Instant> times) {
        return new AnswerInfo(null, 300L, 1L, type, null, List.of(), null, times, null, null);
    }
}
