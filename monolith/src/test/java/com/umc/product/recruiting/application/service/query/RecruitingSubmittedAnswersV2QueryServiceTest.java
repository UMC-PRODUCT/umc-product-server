package com.umc.product.recruiting.application.service.query;

import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.APPLICANT_MEMBER_ID;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.form.application.port.in.query.GetFormResponseUseCase;
import com.umc.product.form.application.port.in.query.GetFormUseCase;
import com.umc.product.form.application.port.in.query.dto.AnswerInfo;
import com.umc.product.form.application.port.in.query.dto.FormResponseWithAnswersInfo;
import com.umc.product.form.application.port.in.query.dto.FormWithStructureInfo;
import com.umc.product.form.domain.enums.FormResponseStatus;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationFixtures;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

@ExtendWith(MockitoExtension.class)
@DisplayName("제출한 답변 조회")
class RecruitingSubmittedAnswersV2QueryServiceTest {

    private static final Long APPLICATION_ID = 11L;

    @Mock
    RecruitingMyApplicationReader applicationReader;
    @Mock
    GetFormResponseUseCase getFormResponseUseCase;
    @Mock
    GetFormUseCase getFormUseCase;
    @Mock
    RecruitingApplicationFormSectionAssembler sectionAssembler;
    @Mock
    RecruitingAnswerFileReader fileReader;
    @Mock
    RecruitingApplicationSchoolReader schoolReader;
    @Mock
    RecruitingSubmittedAnswerAssembler answerAssembler;

    @InjectMocks
    RecruitingSubmittedAnswersV2QueryService service;

    private final RecruitingApplication application = RecruitingApplicationFixtures.application(
        APPLICATION_ID,
        RecruitingApplicationFixtures.publishedNotice(1L, 10L),
        RecruitingApplicationStatus.SUBMITTED
    );

    @Test
    @DisplayName("지원서에 연결된 form 응답이 없으면 404 RECRUITING-0004다")
    void missingFormResponseIsNotFound() {
        // given
        given(applicationReader.getShown(APPLICANT_MEMBER_ID, APPLICATION_ID)).willReturn(application);
        given(getFormResponseUseCase.findResponseWithAnswers(application.getFormResponseId()))
            .willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> service.getMyApplicationAnswers(APPLICANT_MEMBER_ID, APPLICATION_ID))
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_NOT_FOUND);
    }

    @Test
    @DisplayName("문항 구조는 지금 활성 문항이 아니라 내가 답한 문항 ID로 조회한다")
    void readsStructureByAnsweredQuestionIds() {
        // given
        given(applicationReader.getShown(APPLICANT_MEMBER_ID, APPLICATION_ID)).willReturn(application);
        given(getFormResponseUseCase.findResponseWithAnswers(application.getFormResponseId()))
            .willReturn(Optional.of(response(APPLICANT_MEMBER_ID, List.of(
                AnswerInfo.builder().questionId(101L).textValue("답").build(),
                AnswerInfo.builder().questionId(102L).textValue("비활성 문항의 답").build()
            ))));
        given(getFormUseCase.getFormWithStructureByQuestionIds(any(), any()))
            .willReturn(FormWithStructureInfo.builder().sections(List.of()).build());
        given(sectionAssembler.assembleFor(any(), any(), any(), any())).willReturn(List.of());
        given(schoolReader.readByApplicationId(anyList())).willReturn(Map.of());
        given(fileReader.read(anyList())).willReturn(Map.of());
        given(answerAssembler.assemble(anyList(), anyMap())).willReturn(Map.of());

        // when
        service.getMyApplicationAnswers(APPLICANT_MEMBER_ID, APPLICATION_ID);

        // then
        then(getFormUseCase).should()
            .getFormWithStructureByQuestionIds(application.getApplicationForm().getFormId(), Set.of(101L, 102L));
    }

    private FormResponseWithAnswersInfo response(Long respondentMemberId, List<AnswerInfo> answers) {
        return new FormResponseWithAnswersInfo(
            application.getFormResponseId(),
            application.getApplicationForm().getFormId(),
            respondentMemberId,
            FormResponseStatus.SUBMITTED,
            Instant.parse("2026-08-03T00:00:00Z"),
            null,
            null,
            null,
            null,
            answers
        );
    }
}
