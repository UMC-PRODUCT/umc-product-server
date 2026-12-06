package com.umc.product.recruiting.domain;

import java.time.Instant;
import java.util.List;

import org.springframework.test.util.ReflectionTestUtils;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;

/**
 * 지원 가능 여부 판단 테스트용 회차·지원서. 회차 일정은 하나로 고정한다.
 */
public final class RecruitingApplicationFixtures {

    public static final Long GISU_ID = 1L;
    public static final Long APPLICANT_MEMBER_ID = 7L;
    public static final String APPLICANT_EMAIL = "applicant@example.com";
    public static final String APPLICANT_NAME = "지원자";

    public static final Instant DOCUMENT_START = Instant.parse("2026-08-01T00:00:00Z");
    public static final Instant DURING_APPLICATION = Instant.parse("2026-08-03T00:00:00Z");
    public static final Instant DOCUMENT_END = Instant.parse("2026-08-08T00:00:00Z");
    public static final Instant DOCUMENT_RESULT = Instant.parse("2026-08-10T00:00:00Z");
    public static final Instant INTERVIEW_START = Instant.parse("2026-08-11T00:00:00Z");
    public static final Instant INTERVIEW_END = Instant.parse("2026-08-12T11:00:00Z");
    public static final Instant FINAL_RESULT = Instant.parse("2026-08-16T00:00:00Z");

    private RecruitingApplicationFixtures() {
    }

    /**
     * 접수 중(OPEN)인 정규 회차와 게시된 지원 양식.
     */
    public static RecruitingApplicationForm publishedNotice(Long roundId, Long schoolId) {
        RecruitingRound round = RecruitingRound.createRegular(
            RecruitingSeason.create(GISU_ID, schoolId),
            RecruitingRoundConfiguration.of(
                List.of(ChallengerTrack.WEB_PRODUCT_ENGINEER),
                false,
                DOCUMENT_START,
                DOCUMENT_END,
                DOCUMENT_RESULT,
                true,
                INTERVIEW_START,
                INTERVIEW_END,
                FINAL_RESULT,
                null,
                "공고 본문",
                null
            )
        );
        ReflectionTestUtils.setField(round, "id", roundId);
        round.open();
        RecruitingApplicationForm form = RecruitingApplicationForm.create(round, 100L + roundId);
        form.publish(List.of(ChallengerTrack.WEB_PRODUCT_ENGINEER));
        return form;
    }

    public static RecruitingApplicant applicant(Long schoolId) {
        return RecruitingApplicant.of(APPLICANT_MEMBER_ID, schoolId, APPLICANT_NAME, APPLICANT_EMAIL);
    }

    /**
     * 지원자 회원의 지원서. 상태 전이 규칙과 상관없이 상태를 바로 넣는다.
     */
    public static RecruitingApplication application(
        Long applicationId,
        RecruitingApplicationForm notice,
        RecruitingApplicationStatus status
    ) {
        RecruitingApplication application = RecruitingApplication.createMemberDraft(
            notice,
            300L + applicationId,
            APPLICANT_MEMBER_ID,
            RecruitingApplicantProfile.create(
                notice.getRound(),
                "홍길동",
                RecruitingApplicantEmail.from(APPLICANT_EMAIL),
                ChallengerTrack.WEB_PRODUCT_ENGINEER,
                null
            ),
            String.format("K%05d", applicationId)
        );
        ReflectionTestUtils.setField(application, "id", applicationId);
        ReflectionTestUtils.setField(application, "status", status);
        return application;
    }
}
