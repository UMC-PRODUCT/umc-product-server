package com.umc.product.recruiting.application.service.command;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.form.application.port.in.command.dto.AnswerCommand;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationQuestionScopeInfo;
import com.umc.product.recruiting.domain.RecruitingApplicationFixtures;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;
import com.umc.product.storage.application.port.in.query.GetFileUseCase;
import com.umc.product.storage.application.port.in.query.dto.FileMetadataInfo;
import com.umc.product.storage.domain.enums.FileCategory;
import com.umc.product.storage.domain.exception.StorageErrorCode;
import com.umc.product.storage.domain.exception.StorageException;

@ExtendWith(MockitoExtension.class)
@DisplayName("지원서 답변 검사")
class RecruitingApplicationAnswerGuardTest {

    private static final Long MEMBER_ID = RecruitingApplicationFixtures.APPLICANT_MEMBER_ID;
    private static final Long QUESTION_ID = 1L;
    private static final RecruitingApplicationQuestionScopeInfo SCOPE = new RecruitingApplicationQuestionScopeInfo(
        Set.of(QUESTION_ID),
        Set.of()
    );
    /**
     * 픽스처 회차의 면접 기간 첫날(한국 시간 2026-08-11) 09:00 칸.
     */
    private static final Instant FIRST_SLOT = Instant.parse("2026-08-11T00:00:00Z");

    @Mock
    GetFileUseCase getFileUseCase;

    @InjectMocks
    RecruitingApplicationAnswerGuard guard;

    private final RecruitingRound round = RecruitingApplicationFixtures.publishedNotice(1L, 10L).getRound();

    @Test
    @DisplayName("고른 파트 밖 문항에 답하면 400 RECRUITING-0324로 거절한다")
    void rejectsAnswerOutOfScope() {
        List<AnswerCommand> answers = List.of(answer(2L, null, null));

        assertThatThrownBy(() -> guard.check(answers, SCOPE, round, MEMBER_ID))
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_ANSWER_OUT_OF_SCOPE);
    }

    @Test
    @DisplayName("면접 칸 밖 시각이 하나라도 있으면 400 RECRUITING-0333으로 거절한다")
    void rejectsInterviewTimeOutOfSlot() {
        List<AnswerCommand> answers = List.of(
            answer(QUESTION_ID, List.of(FIRST_SLOT, FIRST_SLOT.minusSeconds(1800)), null)
        );

        assertThatThrownBy(() -> guard.check(answers, SCOPE, round, MEMBER_ID))
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_INTERVIEW_TIME_OUT_OF_SLOT);
    }

    @Test
    @DisplayName("포트폴리오가 아닌 파일을 첨부하면 403 STORAGE-0016으로 거절한다")
    void rejectsNonPortfolioFile() {
        List<AnswerCommand> answers = List.of(answer(QUESTION_ID, List.of(FIRST_SLOT), List.of("file-1")));
        given(getFileUseCase.batchGetUsableByIds(List.of("file-1"), MEMBER_ID))
            .willReturn(List.of(file("file-1", FileCategory.SCHOOL_LOGO)));

        assertThatThrownBy(() -> guard.check(answers, SCOPE, round, MEMBER_ID))
            .isInstanceOf(StorageException.class)
            .extracting("baseCode")
            .isEqualTo(StorageErrorCode.FILE_USE_FORBIDDEN);
    }

    @Test
    @DisplayName("포트폴리오 답에 파일을 두 개 보내면 400 RECRUITING-0335로 거절한다")
    void rejectsTwoPortfolioFiles() {
        List<AnswerCommand> answers = List.of(answer(QUESTION_ID, null, List.of("file-1", "file-2")));

        assertThatThrownBy(() -> guard.check(answers, SCOPE, round, MEMBER_ID))
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_PORTFOLIO_ANSWER_INVALID);
    }

    @Test
    @DisplayName("포트폴리오 답에 링크와 파일을 함께 보내면 400 RECRUITING-0335로 거절한다")
    void rejectsPortfolioLinkWithFile() {
        List<AnswerCommand> answers = List.of(AnswerCommand.builder()
            .questionId(QUESTION_ID)
            .textValue("https://example.com/portfolio")
            .fileIds(List.of("file-1"))
            .build());

        assertThatThrownBy(() -> guard.check(answers, SCOPE, round, MEMBER_ID))
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_PORTFOLIO_ANSWER_INVALID);
    }

    @Test
    @DisplayName("내가 올린 포트폴리오 파일 하나만 보내면 통과한다")
    void acceptsOneOwnPortfolioFile() {
        List<AnswerCommand> answers = List.of(answer(QUESTION_ID, null, List.of("file-1")));
        given(getFileUseCase.batchGetUsableByIds(List.of("file-1"), MEMBER_ID))
            .willReturn(List.of(file("file-1", FileCategory.PORTFOLIO)));

        assertThatCode(() -> guard.check(answers, SCOPE, round, MEMBER_ID)).doesNotThrowAnyException();
    }

    private static AnswerCommand answer(Long questionId, List<Instant> times, List<String> fileIds) {
        return AnswerCommand.builder()
            .questionId(questionId)
            .times(times)
            .fileIds(fileIds)
            .build();
    }

    private static FileMetadataInfo file(String fileId, FileCategory category) {
        return new FileMetadataInfo(fileId, "file.pdf", "pdf", category, "application/pdf", 1L, true, MEMBER_ID, null);
    }
}
