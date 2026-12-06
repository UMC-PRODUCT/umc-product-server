package com.umc.product.recruiting.application.service.command;

import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.APPLICANT_EMAIL;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.APPLICANT_MEMBER_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.application.port.in.command.ManageFormResponseUseCase;
import com.umc.product.form.application.port.in.command.dto.CreateDraftFormResponseCommand;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationPort;
import com.umc.product.recruiting.domain.RecruitingApplicant;
import com.umc.product.recruiting.domain.RecruitingApplicantEmail;
import com.umc.product.recruiting.domain.RecruitingApplicantProfile;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationFixtures;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;

@ExtendWith(MockitoExtension.class)
@DisplayName("제출할 작성 중 지원서 준비")
class RecruitingApplicationDraftPreparerTest {

    @Mock
    LoadRecruitingApplicationPort loadApplicationPort;
    @Mock
    SaveRecruitingApplicationPort saveApplicationPort;
    @Mock
    RecruitingApplicationValidationService validationService;
    @Mock
    RecruitingApplicationKeyIssuer applicationKeyIssuer;
    @Mock
    ManageFormResponseUseCase manageFormResponseUseCase;

    @InjectMocks
    RecruitingApplicationDraftPreparer preparer;

    private final RecruitingApplicationForm notice = RecruitingApplicationFixtures.publishedNotice(1L, 10L);
    private final RecruitingApplicant applicant = RecruitingApplicationFixtures.applicant(10L);

    @Test
    @DisplayName("이어 쓸 지원서가 없으면 form 응답을 회원 ID·폼 ID로 만들고 새 지원서를 저장한다")
    void createsNewDraftWithFormResponse() {
        // given
        given(applicationKeyIssuer.issue(APPLICANT_EMAIL)).willReturn("A1B2C3");
        given(manageFormResponseUseCase.createDraft(CreateDraftFormResponseCommand.builder()
            .formId(notice.getFormId())
            .respondentMemberId(APPLICANT_MEMBER_ID)
            .build())).willReturn(500L);
        given(saveApplicationPort.saveNew(any())).willAnswer(invocation -> invocation.getArgument(0));

        // when
        RecruitingApplication prepared = preparer.prepare(null, notice, applicant, profile("이순신"));

        // then
        then(saveApplicationPort).should().saveNew(prepared);
    }

    @Test
    @DisplayName("이어 쓸 지원서가 있으면 form 응답을 새로 만들지 않고 그 지원서의 기본 정보만 바꾼다")
    void resumesDraftWithoutCreatingFormResponse() {
        // given
        RecruitingApplication draft = RecruitingApplicationFixtures.application(
            11L,
            notice,
            RecruitingApplicationStatus.DRAFT
        );
        given(loadApplicationPort.getByIdWithDetailsForUpdate(11L)).willReturn(draft);

        // when
        RecruitingApplication prepared = preparer.prepare(11L, notice, applicant, profile("이순신"));

        // then
        assertThat(prepared).isSameAs(draft);
        assertThat(prepared.getApplicantName()).isEqualTo("이순신");
        then(validationService).should().validateFormResponseOwnership(draft, APPLICANT_MEMBER_ID);
        then(manageFormResponseUseCase).should(never()).createDraft(any());
        then(saveApplicationPort).should(never()).saveNew(any());
    }

    private RecruitingApplicantProfile profile(String name) {
        return RecruitingApplicantProfile.create(
            notice.getRound(),
            name,
            RecruitingApplicantEmail.from(APPLICANT_EMAIL),
            ChallengerTrack.WEB_PRODUCT_ENGINEER,
            null
        );
    }
}
