package com.umc.product.recruiting.application.service.command;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.umc.product.form.application.port.in.command.dto.AnswerCommand;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationQuestionScopeInfo;
import com.umc.product.recruiting.domain.RecruitingInterviewSlots;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;
import com.umc.product.storage.application.port.in.query.GetFileUseCase;
import com.umc.product.storage.domain.enums.FileCategory;
import com.umc.product.storage.domain.exception.StorageErrorCode;
import com.umc.product.storage.domain.exception.StorageException;

import lombok.RequiredArgsConstructor;

/**
 * form에 답변을 넘기기 전에 리크루팅만 아는 답변 규칙을 본다: 고른 파트의 문항인지, 면접 칸 안의 시각인지,
 * 포트폴리오를 링크나 파일 하나로만 냈는지, 내가 올린 포트폴리오 파일인지.
 * 형식·선택지·필수 문항은 form이, 파일 크기·확장자는 storage가 본다.
 */
@Component
@RequiredArgsConstructor
public class RecruitingApplicationAnswerGuard {

    private final GetFileUseCase getFileUseCase;

    public void check(
        List<AnswerCommand> answers,
        RecruitingApplicationQuestionScopeInfo scope,
        RecruitingRound round,
        Long memberId
    ) {
        checkScope(answers, scope);
        checkInterviewTimes(answers, round);
        checkPortfolioAnswerShape(answers);
        checkPortfolioFiles(answers, memberId);
    }

    private static void checkScope(List<AnswerCommand> answers, RecruitingApplicationQuestionScopeInfo scope) {
        if (answers.stream().anyMatch(answer -> !scope.allowedQuestionIds().contains(answer.questionId()))) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_ANSWER_OUT_OF_SCOPE);
        }
    }

    /**
     * form은 SCHEDULE이 아닌 답의 시각도 저장하므로 문항 유형과 관계없이 모든 답의 시각을 본다.
     */
    private static void checkInterviewTimes(List<AnswerCommand> answers, RecruitingRound round) {
        List<Instant> times = answers.stream()
            .map(AnswerCommand::times)
            .filter(Objects::nonNull)
            .flatMap(Collection::stream)
            .toList();
        if (!RecruitingInterviewSlots.of(round).containsAll(times)) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_INTERVIEW_TIME_OUT_OF_SLOT);
        }
    }

    /**
     * 리크루팅 화면에서 파일을 받는 문항은 포트폴리오뿐이고, 링크 입력과 PDF 파일 하나 중 하나만 받는다.
     */
    private static void checkPortfolioAnswerShape(List<AnswerCommand> answers) {
        boolean invalid = answers.stream()
            .filter(answer -> answer.fileIds() != null && !answer.fileIds().isEmpty())
            .anyMatch(answer -> answer.fileIds().size() > 1
                || (answer.textValue() != null && !answer.textValue().isBlank()));
        if (invalid) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_PORTFOLIO_ANSWER_INVALID);
        }
    }

    private void checkPortfolioFiles(List<AnswerCommand> answers, Long memberId) {
        List<String> fileIds = answers.stream()
            .map(AnswerCommand::fileIds)
            .filter(Objects::nonNull)
            .flatMap(Collection::stream)
            .distinct()
            .toList();
        if (fileIds.isEmpty()) {
            return;
        }
        boolean notPortfolio = getFileUseCase.batchGetUsableByIds(fileIds, memberId).stream()
            .anyMatch(file -> file.category() != FileCategory.PORTFOLIO);
        if (notPortfolio) {
            throw new StorageException(StorageErrorCode.FILE_USE_FORBIDDEN);
        }
    }
}
