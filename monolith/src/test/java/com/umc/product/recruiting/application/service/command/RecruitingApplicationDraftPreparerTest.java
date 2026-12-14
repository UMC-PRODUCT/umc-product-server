package com.umc.product.recruiting.application.service.command;

import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.APPLICANT_EMAIL;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.APPLICANT_MEMBER_ID;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationPort;
import com.umc.product.recruiting.domain.RecruitingApplicant;
import com.umc.product.recruiting.domain.RecruitingApplicantEmail;
import com.umc.product.recruiting.domain.RecruitingApplicantProfile;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationFixtures;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;

@ExtendWith(MockitoExtension.class)
@DisplayName("제출할 작성 중 지원서 준비")
class RecruitingApplicationDraftPreparerTest {

    @Mock
    SaveRecruitingApplicationPort saveApplicationPort;
    @Mock
    RecruitingApplicationKeyIssuer applicationKeyIssuer;
    @Mock
    RecruitingApplicationFormResponseWriter formResponseWriter;

    @InjectMocks
    RecruitingApplicationDraftPreparer preparer;

    private final RecruitingApplicationForm notice = RecruitingApplicationFixtures.publishedNotice(1L, 10L);
    private final RecruitingApplicant applicant = RecruitingApplicationFixtures.applicant(10L);

    @Test
    @DisplayName("form 응답을 회원 ID·폼 ID로 만들고 새 지원서를 저장한다")
    void createsNewDraftWithFormResponse() {
        // given
        given(applicationKeyIssuer.issue(APPLICANT_EMAIL)).willReturn("A1B2C3");
        given(formResponseWriter.createDraft(notice.getFormId(), APPLICANT_MEMBER_ID)).willReturn(500L);
        given(saveApplicationPort.saveNew(any())).willAnswer(invocation -> invocation.getArgument(0));

        // when
        RecruitingApplication prepared = preparer.prepare(notice, applicant, profile("이순신"));

        // then
        then(saveApplicationPort).should().saveNew(prepared);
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
