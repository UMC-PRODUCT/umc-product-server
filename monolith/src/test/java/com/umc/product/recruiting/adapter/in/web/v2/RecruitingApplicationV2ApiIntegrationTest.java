package com.umc.product.recruiting.adapter.in.web.v2;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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
import com.umc.product.form.application.port.in.command.ManageFormSectionUseCase;
import com.umc.product.form.application.port.in.command.ManageFormUseCase;
import com.umc.product.form.application.port.in.command.ManageQuestionUseCase;
import com.umc.product.form.application.port.in.command.dto.CreateDraftFormCommand;
import com.umc.product.form.application.port.in.command.dto.CreateFormSectionCommand;
import com.umc.product.form.application.port.in.command.dto.CreateQuestionCommand;
import com.umc.product.form.application.port.in.command.dto.PublishFormCommand;
import com.umc.product.form.domain.enums.QuestionType;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.application.port.out.SaveMemberPort;
import com.umc.product.member.domain.Member;
import com.umc.product.organization.application.port.out.command.SaveGisuPort;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.organization.domain.Gisu;
import com.umc.product.organization.domain.School;
import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationFormPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingFormSectionPolicyPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingRoundPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingSeasonPort;
import com.umc.product.recruiting.domain.RecruitingApplicantEmail;
import com.umc.product.recruiting.domain.RecruitingApplicantProfile;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingFormSectionPolicy;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingRoundConfiguration;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.SchoolFixture;

@DisplayName("리크루팅 V2 지원하기")
class RecruitingApplicationV2ApiIntegrationTest extends IntegrationTestSupport {

    private static final String ELIGIBILITY_PATH = "/api/v2/recruiting/applications/eligibility";
    private static final String FORM_PATH = "/api/v2/recruiting/notices/{noticeId}/application-form";
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final Long FORM_OWNER_ID = 9001L;
    private static final String TOKEN = "recruiting-apply-token";
    private static final String MEMBER_EMAIL = "applicant@test.com";
    private static final ChallengerTrack TRACK = ChallengerTrack.WEB_PRODUCT_ENGINEER;
    private static final ChallengerTrack OTHER_TRACK = ChallengerTrack.PLAN;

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
    private SaveRecruitingFormSectionPolicyPort saveSectionPolicyPort;
    @Autowired
    private ManageFormUseCase manageFormUseCase;
    @Autowired
    private ManageFormSectionUseCase manageFormSectionUseCase;
    @Autowired
    private ManageQuestionUseCase manageQuestionUseCase;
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
        RecruitingApplicationForm notice = saveNotice(now.minus(Duration.ofDays(1))).notice();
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
    @DisplayName("지원서 양식은 공통·모든 파트 섹션과 면접 기간 날짜별 30분 칸을 응답한다")
    void returnsApplicationFormWithSectionsAndInterviewSlots() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));

        // when & then
        perform(get(FORM_PATH, fixture.noticeId()), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.noticeId").value(fixture.noticeId()))
            .andExpect(jsonPath("$.result.sections.length()").value(3))
            .andExpect(jsonPath("$.result.sections[0].type").value("COMMON"))
            .andExpect(jsonPath("$.result.sections[0].questions[0].questionId").value(fixture.commonQuestionId()))
            .andExpect(jsonPath("$.result.sections[0].questions[0].type").value("SHORT_TEXT"))
            .andExpect(jsonPath("$.result.sections[0].questions[0].required").value(true))
            .andExpect(jsonPath("$.result.sections[0].questions[1].type").value("SCHEDULE"))
            .andExpect(jsonPath("$.result.sections[1].type").value("TRACK"))
            .andExpect(jsonPath("$.result.sections[1].track").value(TRACK.name()))
            .andExpect(jsonPath("$.result.sections[2].track").value(OTHER_TRACK.name()))
            .andExpect(jsonPath("$.result.interviewSlots.length()").value(44))
            .andExpect(jsonPath("$.result.interviewSlots[0]").value(fixture.firstInterviewSlot().toString()));
    }

    @Test
    @DisplayName("마감된 공고의 지원서 양식은 409 RECRUITING-0332를 응답한다")
    void applicationFormOfClosedNoticeIsConflict() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(30)));

        // when & then
        perform(get(FORM_PATH, fixture.noticeId()), memberId)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RECRUITING-0332"));
    }

    @Test
    @DisplayName("다른 학교 공고의 지원서 양식은 404 RECRUITING-0002를 응답한다")
    void applicationFormOfOtherSchoolNoticeIsNotFound() throws Exception {
        // given
        Long otherSchoolMemberId = memberOf(schoolFixture.학교("다른대학교").getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));

        // when & then
        perform(get(FORM_PATH, fixture.noticeId()), otherSchoolMemberId)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("RECRUITING-0002"));
    }

    @Test
    @DisplayName("로그인하지 않으면 지원하기 API 모두 401을 응답한다")
    void anonymousRequestIsUnauthorized() throws Exception {
        // when & then
        mockMvc.perform(get(ELIGIBILITY_PATH).param("noticeId", "1")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(FORM_PATH, 1L)).andExpect(status().isUnauthorized());
    }

    private Long memberOf(Long schoolId) {
        return saveMemberPort.save(Member.create("지원자", "지원자", MEMBER_EMAIL, schoolId, null)).getId();
    }

    /**
     * 실제 폼으로 만든 공고: 공통 섹션(필수 단답 + 면접 가능 시간), 지원 파트 섹션(필수 장문), 다른 파트 섹션(장문).
     * 면접 기간은 서류 마감 사흘 뒤부터 이틀(한국 시간 자정 기준)이다.
     */
    private NoticeFixture saveNotice(Instant documentStartAt) {
        Long formId = manageFormUseCase.createDraft(CreateDraftFormCommand.builder()
            .createdMemberId(FORM_OWNER_ID)
            .title("지원서")
            .isAnonymous(false)
            .allowDuplicateResponses(false)
            .build());
        Long commonSectionId = section(formId, "기본 정보");
        Long commonQuestionId = question(commonSectionId, QuestionType.SHORT_TEXT, "자기소개", true);
        Long scheduleQuestionId = question(commonSectionId, QuestionType.SCHEDULE, "면접 가능 시간", false);
        Long trackSectionId = section(formId, "웹 파트");
        Long trackQuestionId = question(trackSectionId, QuestionType.LONG_TEXT, "웹 경험", true);
        Long otherTrackSectionId = section(formId, "기획 파트");
        Long otherTrackQuestionId = question(otherTrackSectionId, QuestionType.LONG_TEXT, "기획 경험", true);
        manageFormUseCase.publishForm(PublishFormCommand.builder()
            .formId(formId)
            .requesterMemberId(FORM_OWNER_ID)
            .build());

        Instant documentEndAt = documentStartAt.plus(Duration.ofDays(7));
        LocalDate interviewDate = LocalDate.ofInstant(documentEndAt, KOREA_ZONE).plusDays(3);
        Instant interviewStartAt = interviewDate.atStartOfDay(KOREA_ZONE).toInstant();
        Instant interviewEndAt = interviewDate.plusDays(2).atStartOfDay(KOREA_ZONE).toInstant();
        RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), school.getId()));
        RecruitingRound round = RecruitingRound.createRegular(season, "11기 본모집", RecruitingRoundConfiguration.of(
            List.of(TRACK, OTHER_TRACK),
            false,
            documentStartAt,
            documentEndAt,
            documentEndAt.plus(Duration.ofDays(2)),
            true,
            interviewStartAt,
            interviewEndAt,
            interviewEndAt.plus(Duration.ofDays(2)),
            null,
            "공고 본문",
            null
        ));
        round.open();
        RecruitingRound savedRound = saveRoundPort.save(round);
        RecruitingApplicationForm form = RecruitingApplicationForm.create(savedRound, formId);
        form.publish(List.of(TRACK, OTHER_TRACK));
        RecruitingApplicationForm notice = saveApplicationFormPort.save(form);
        saveSectionPolicyPort.save(RecruitingFormSectionPolicy.createCommon(notice, commonSectionId));
        saveSectionPolicyPort.save(RecruitingFormSectionPolicy.createTrack(notice, trackSectionId, TRACK));
        saveSectionPolicyPort.save(RecruitingFormSectionPolicy.createTrack(notice, otherTrackSectionId, OTHER_TRACK));
        return new NoticeFixture(
            notice,
            commonQuestionId,
            scheduleQuestionId,
            trackQuestionId,
            otherTrackQuestionId,
            interviewDate.atTime(9, 0).atZone(KOREA_ZONE).toInstant()
        );
    }

    private Long section(Long formId, String title) {
        return manageFormSectionUseCase.createSection(CreateFormSectionCommand.builder()
            .formId(formId)
            .requesterMemberId(FORM_OWNER_ID)
            .title(title)
            .build());
    }

    private Long question(Long sectionId, QuestionType type, String title, boolean required) {
        return manageQuestionUseCase.createQuestion(CreateQuestionCommand.builder()
            .sectionId(sectionId)
            .requesterMemberId(FORM_OWNER_ID)
            .type(type)
            .title(title)
            .isRequired(required)
            .build());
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

    private record NoticeFixture(
        RecruitingApplicationForm notice,
        Long commonQuestionId,
        Long scheduleQuestionId,
        Long trackQuestionId,
        Long otherTrackQuestionId,
        Instant firstInterviewSlot
    ) {
        Long noticeId() {
            return notice.getRound().getId();
        }
    }
}
