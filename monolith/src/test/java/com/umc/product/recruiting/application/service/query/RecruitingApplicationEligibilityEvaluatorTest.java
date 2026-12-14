package com.umc.product.recruiting.application.service.query;

import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.APPLICANT_EMAIL;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.APPLICANT_MEMBER_ID;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.DURING_APPLICATION;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.GISU_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.member.application.port.in.query.dto.MemberInfo;
import com.umc.product.member.domain.exception.MemberDomainException;
import com.umc.product.member.domain.exception.MemberErrorCode;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationFormPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingRoundPort;
import com.umc.product.recruiting.domain.RecruitingApplicationEligibility;
import com.umc.product.recruiting.domain.RecruitingApplicationFixtures;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason;

@ExtendWith(MockitoExtension.class)
@DisplayName("지원 가능 여부 판단 묶음")
class RecruitingApplicationEligibilityEvaluatorTest {

    private static final Long NOTICE_ID = 1L;
    private static final Long MY_SCHOOL = 10L;
    private static final Long OTHER_SCHOOL = 20L;

    @Mock
    GetMemberUseCase getMemberUseCase;
    @Mock
    GetGisuUseCase getGisuUseCase;
    @Mock
    LoadRecruitingRoundPort loadRoundPort;
    @Mock
    LoadRecruitingApplicationFormPort loadApplicationFormPort;
    @Mock
    LoadRecruitingApplicationPort loadApplicationPort;

    RecruitingApplicationEligibilityEvaluator evaluator;

    @BeforeEach
    void setUp() {
        evaluator = new RecruitingApplicationEligibilityEvaluator(
            getMemberUseCase,
            new RecruitingNoticeV2Finder(getGisuUseCase, loadRoundPort, loadApplicationFormPort),
            loadApplicationPort
        );
    }

    @Test
    @DisplayName("다른 학교 공고는 404가 아니라 NOT_MY_SCHOOL 사유로 판단한다")
    void otherSchoolNoticeIsReasonNotNotFound() {
        // given
        given(getMemberUseCase.getById(APPLICANT_MEMBER_ID)).willReturn(member(MY_SCHOOL));
        givenVisibleOpenNotice(RecruitingApplicationFixtures.publishedNotice(NOTICE_ID, OTHER_SCHOOL));
        given(loadApplicationPort.listByGisuIdAndApplicant(GISU_ID, APPLICANT_MEMBER_ID, APPLICANT_EMAIL))
            .willReturn(List.of());

        // when
        RecruitingApplicationEligibility eligibility = evaluator.evaluate(
            evaluator.getTarget(NOTICE_ID, DURING_APPLICATION),
            evaluator.getApplicant(APPLICANT_MEMBER_ID),
            DURING_APPLICATION,
            Duration.ZERO
        );

        // then
        assertThat(eligibility.reasons()).containsExactly(RecruitingIneligibleReason.NOT_MY_SCHOOL);
    }

    @Test
    @DisplayName("학교가 없는 회원은 400 MEMBER-0009로 거절한다")
    void memberWithoutSchoolIsRejected() {
        // given
        given(getMemberUseCase.getById(APPLICANT_MEMBER_ID)).willReturn(member(null));

        // when & then
        assertThatThrownBy(() -> evaluator.getApplicant(APPLICANT_MEMBER_ID))
            .isInstanceOf(MemberDomainException.class)
            .extracting("baseCode")
            .isEqualTo(MemberErrorCode.MEMBER_SCHOOL_NOT_ASSIGNED);
    }

    private void givenVisibleOpenNotice(RecruitingApplicationForm notice) {
        RecruitingRound round = notice.getRound();
        ReflectionTestUtils.setField(round.getSeason(), "id", 100L);
        given(getGisuUseCase.findGisuByDate(DURING_APPLICATION)).willReturn(Optional.of(new GisuInfo(
            GISU_ID,
            10L,
            Instant.parse("2026-03-01T00:00:00Z"),
            Instant.parse("2026-12-31T00:00:00Z"),
            true
        )));
        given(loadRoundPort.findById(NOTICE_ID)).willReturn(Optional.of(round));
        given(loadApplicationFormPort.findByRoundId(NOTICE_ID)).willReturn(Optional.of(notice));
        given(loadRoundPort.listBySeasonId(100L)).willReturn(List.of(round));
        given(loadApplicationFormPort.listByRoundIds(List.of(NOTICE_ID))).willReturn(List.of(notice));
    }

    private static MemberInfo member(Long schoolId) {
        return MemberInfo.builder()
            .id(APPLICANT_MEMBER_ID)
            .name("지원자")
            .email(APPLICANT_EMAIL)
            .schoolId(schoolId)
            .build();
    }
}
