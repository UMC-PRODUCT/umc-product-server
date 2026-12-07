package com.umc.product.recruiting.application.service.query;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.form.application.port.in.query.GetFormResponseUseCase;
import com.umc.product.form.application.port.in.query.GetFormUseCase;
import com.umc.product.form.application.port.in.query.dto.AnswerInfo;
import com.umc.product.form.application.port.in.query.dto.FormResponseWithAnswersInfo;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.application.port.in.query.GetMyRecruitingApplicationAnswersV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormSectionInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingInterviewSlots;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

/**
 * 내 지원서에 제출한 답변. 문항 구조는 지금 활성 문항이 아니라 내가 답한 문항으로 만든다.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingSubmittedAnswersV2QueryService implements GetMyRecruitingApplicationAnswersV2UseCase {

    private final RecruitingMyApplicationReader applicationReader;
    private final GetFormResponseUseCase getFormResponseUseCase;
    private final GetFormUseCase getFormUseCase;
    private final RecruitingApplicationFormSectionAssembler sectionAssembler;
    private final RecruitingAnswerFileReader fileReader;
    private final RecruitingApplicationSchoolReader schoolReader;
    private final RecruitingSubmittedAnswerAssembler answerAssembler;

    @Override
    public RecruitingSubmittedAnswersV2Info getMyApplicationAnswers(Long memberId, Long applicationId) {
        RecruitingApplication application = applicationReader.getShown(memberId, applicationId);
        List<AnswerInfo> answers = getAnswers(application);
        Set<Long> answeredQuestionIds = answers.stream().map(AnswerInfo::questionId).collect(Collectors.toSet());
        List<RecruitingApplicationFormSectionInfo> sections = sectionAssembler.assembleFor(
            application.getApplicationForm().getId(),
            getFormUseCase.getFormWithStructureByQuestionIds(
                application.getApplicationForm().getFormId(),
                answeredQuestionIds
            ),
            application.getFirstChoice(),
            application.getSecondChoice()
        );
        List<AnswerInfo> shownAnswers = answersIn(sections, answers);
        Map<Long, SchoolDetailInfo> schools = schoolReader.readByApplicationId(List.of(application));
        return RecruitingSubmittedAnswersV2Info.of(
            application,
            schools.get(application.getId()),
            RecruitingInterviewSlots.of(application.getRound()).startTimes(),
            sections,
            answerAssembler.assemble(shownAnswers, fileReader.read(shownAnswers))
        );
    }

    /**
     * 화면에 나오는 섹션의 답만 남긴다. 지원 파트 밖 섹션에 남은 답의 파일은 읽지도 서명하지도 않는다.
     */
    private static List<AnswerInfo> answersIn(
        List<RecruitingApplicationFormSectionInfo> sections,
        List<AnswerInfo> answers
    ) {
        Set<Long> shownQuestionIds = sections.stream()
            .flatMap(section -> section.questions().stream())
            .map(RecruitingApplicationFormSectionInfo.Question::questionId)
            .collect(Collectors.toSet());
        return answers.stream()
            .filter(answer -> shownQuestionIds.contains(answer.questionId()))
            .toList();
    }

    private List<AnswerInfo> getAnswers(RecruitingApplication application) {
        return getFormResponseUseCase.findResponseWithAnswers(application.getFormResponseId())
            .filter(response -> application.isAnsweredBy(
                response.id(),
                response.formId(),
                response.respondentMemberId()
            ))
            .map(FormResponseWithAnswersInfo::answers)
            .orElseThrow(() -> new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_NOT_FOUND));
    }
}
