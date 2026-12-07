package com.umc.product.recruiting.application.service.query;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.form.application.port.in.query.GetFormResponseUseCase;
import com.umc.product.form.application.port.in.query.dto.AnswerInfo;
import com.umc.product.form.domain.enums.QuestionType;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationInterviewAvailabilityUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingInterviewAvailabilityInfo;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationPort;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationState;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingApplicationInterviewAvailabilityQueryService
    implements GetRecruitingApplicationInterviewAvailabilityUseCase {

    private final LoadRecruitingApplicationPort loadApplicationPort;
    private final GetFormResponseUseCase getFormResponseUseCase;

    /**
     * 제출 때 이미 면접 칸 안인지 검사했으므로 여기서는 거르지 않는다. SCHEDULE 문항이 여럿이면 시각을 합치고 같은 시각은 한 번만 넣는다.
     */
    @Override
    public RecruitingInterviewAvailabilityInfo getByApplicationId(Long applicationId) {
        RecruitingApplication application = loadApplicationPort.findById(applicationId)
            .filter(found -> RecruitingApplicationState.from(found.getStatus()) == RecruitingApplicationState.SUBMITTED)
            .orElseThrow(() -> new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_NOT_FOUND));
        List<AnswerInfo> answers = getFormResponseUseCase.findResponseWithAnswers(application.getFormResponseId())
            .map(response -> response.answers())
            .orElseGet(List::of);
        return new RecruitingInterviewAvailabilityInfo(
            application.getId(),
            application.getRound().getId(),
            answers.stream()
                .filter(answer -> answer.answeredAsType() == QuestionType.SCHEDULE)
                .map(AnswerInfo::times)
                .filter(Objects::nonNull)
                .flatMap(Collection::stream)
                .distinct()
                .sorted()
                .toList()
        );
    }
}
