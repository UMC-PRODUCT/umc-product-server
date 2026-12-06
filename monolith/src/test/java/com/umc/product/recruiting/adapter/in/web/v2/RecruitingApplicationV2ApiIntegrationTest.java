package com.umc.product.recruiting.adapter.in.web.v2;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.application.port.out.SaveMemberPort;
import com.umc.product.member.domain.Member;
import com.umc.product.organization.application.port.out.command.SaveGisuPort;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.organization.domain.Gisu;
import com.umc.product.organization.domain.School;
import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationFormPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingRoundPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingSeasonPort;
import com.umc.product.recruiting.domain.RecruitingApplicantEmail;
import com.umc.product.recruiting.domain.RecruitingApplicantProfile;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingRoundConfiguration;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.SchoolFixture;

@DisplayName("리크루팅 V2 지원하기")
class RecruitingApplicationV2ApiIntegrationTest extends IntegrationTestSupport {

    private static final String ELIGIBILITY_PATH = "/api/v2/recruiting/applications/eligibility";
    private static final String TOKEN = "recruiting-apply-token";
    private static final String MEMBER_EMAIL = "applicant@test.com";
    private static final ChallengerTrack TRACK = ChallengerTrack.WEB_PRODUCT_ENGINEER;

    @Autowired
    private Clock clock;
    @Autowired
    private SchoolFixture schoolFixture;
    @Autowired
    private LoadGisuPort loadGisuPort;
    @Autowired
    private SaveGisuPort saveGisuPort;
    @Autowired
    private SaveMemberPort saveMemberPort;
    @Autowired
    private SaveRecruitingSeasonPort saveSeasonPort;
    @Autowired
    private SaveRecruitingRoundPort saveRoundPort;
    @Autowired
    private SaveRecruitingApplicationFormPort saveApplicationFormPort;
    @Autowired
    private SaveRecruitingApplicationPort saveApplicationPort;
    @Autowired
    private RefreshMaintenanceStateUseCase refreshMaintenanceStateUseCase;

    private Instant now;
    private Gisu gisu;
    private School school;

    @BeforeEach
    void setUp() {
        refreshMaintenanceStateUseCase.refresh();
        now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        // 시드 마이그레이션의 기수가 오늘을 포함하면 그 기수를 쓰고, 없을 때만 만든다.
        gisu = loadGisuPort.findGisuByDate(now).orElseGet(() -> saveGisuPort.save(Gisu.create(
            1622L,
            now.minus(Duration.ofDays(30)),
            now.plus(Duration.ofDays(150)),
            false
        )));
        school = schoolFixture.학교("UMC대학교");
    }

    @Test
    @DisplayName("이 공고에 제출한 지원서가 있으면 SUBMITTED와 지원서 ID, ALREADY_APPLIED를 응답한다")
    void eligibilityShowsSubmittedApplication() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        RecruitingApplicationForm notice = saveOpenNotice();
        RecruitingApplication submitted = saveSubmittedApplication(notice, memberId);

        // when & then
        perform(get(ELIGIBILITY_PATH).param("noticeId", String.valueOf(notice.getRound().getId())), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.applicationState").value("SUBMITTED"))
            .andExpect(jsonPath("$.result.canApply").value(false))
            .andExpect(jsonPath("$.result.applicationId").value(submitted.getId()))
            .andExpect(jsonPath("$.result.reasons[0]").value("ALREADY_APPLIED"));
    }

    @Test
    @DisplayName("로그인하지 않으면 401을 응답한다")
    void anonymousRequestIsUnauthorized() throws Exception {
        // when & then
        mockMvc.perform(get(ELIGIBILITY_PATH).param("noticeId", "1")).andExpect(status().isUnauthorized());
    }

    private Long memberOf(Long schoolId) {
        return saveMemberPort.save(Member.create("지원자", "지원자", MEMBER_EMAIL, schoolId, null)).getId();
    }

    private RecruitingApplicationForm saveOpenNotice() {
        RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), school.getId()));
        RecruitingRound round = RecruitingRound.createRegular(season, "11기 본모집", configuration());
        round.open();
        RecruitingRound saved = saveRoundPort.save(round);
        RecruitingApplicationForm form = RecruitingApplicationForm.create(saved, 1L);
        form.publish(List.of(TRACK));
        return saveApplicationFormPort.save(form);
    }

    private RecruitingRoundConfiguration configuration() {
        Instant documentStartAt = now.minus(Duration.ofDays(1));
        Instant documentEndAt = documentStartAt.plus(Duration.ofDays(7));
        return RecruitingRoundConfiguration.of(
            List.of(TRACK),
            false,
            documentStartAt,
            documentEndAt,
            documentEndAt.plus(Duration.ofDays(2)),
            false,
            null,
            null,
            documentEndAt.plus(Duration.ofDays(9)),
            null,
            "공고 본문",
            null
        );
    }

    private RecruitingApplication saveSubmittedApplication(RecruitingApplicationForm notice, Long memberId) {
        RecruitingApplication application = RecruitingApplication.createMemberDraft(
            notice,
            1L,
            memberId,
            RecruitingApplicantProfile.create(
                notice.getRound(),
                "지원자",
                RecruitingApplicantEmail.from(MEMBER_EMAIL),
                TRACK,
                null
            ),
            "A1B2C3"
        );
        application.submit(memberId);
        return saveApplicationPort.save(application);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, Long memberId) throws Exception {
        given(jwtTokenProvider.validateAccessToken(TOKEN)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(memberId);
        given(jwtTokenProvider.getRolesFromAccessToken(TOKEN)).willReturn(List.of());
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN));
    }
}
