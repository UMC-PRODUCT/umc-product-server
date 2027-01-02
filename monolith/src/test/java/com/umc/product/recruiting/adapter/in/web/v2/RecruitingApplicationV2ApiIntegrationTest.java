package com.umc.product.recruiting.adapter.in.web.v2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.application.port.in.command.ManageFormSectionUseCase;
import com.umc.product.form.application.port.in.command.ManageFormUseCase;
import com.umc.product.form.application.port.in.command.ManageQuestionUseCase;
import com.umc.product.form.application.port.in.command.dto.CreateDraftFormCommand;
import com.umc.product.form.application.port.in.command.dto.CreateFormSectionCommand;
import com.umc.product.form.application.port.in.command.dto.CreateQuestionCommand;
import com.umc.product.form.application.port.in.command.dto.PublishFormCommand;
import com.umc.product.form.application.port.in.query.GetFormResponseUseCase;
import com.umc.product.form.application.port.in.query.dto.AnswerInfo;
import com.umc.product.form.application.port.in.query.dto.FormResponseWithAnswersInfo;
import com.umc.product.form.domain.enums.FormResponseStatus;
import com.umc.product.form.domain.enums.QuestionType;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.application.port.out.SaveMemberPort;
import com.umc.product.member.domain.Member;
import com.umc.product.organization.application.port.out.command.SaveGisuPort;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.organization.domain.Gisu;
import com.umc.product.organization.domain.School;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationInterviewAvailabilityUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingInterviewAvailabilityInfo;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationPort;
import com.umc.product.recruiting.application.port.out.LockRecruitingApplicantPort;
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
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;
import com.umc.product.storage.application.port.in.command.dto.FileUploadInfo;
import com.umc.product.storage.application.port.out.LoadFileMetadataPort;
import com.umc.product.storage.application.port.out.SaveFileMetadataPort;
import com.umc.product.storage.application.port.out.dto.StorageObjectInfo;
import com.umc.product.storage.domain.FileMetadata;
import com.umc.product.storage.domain.enums.FileCategory;
import com.umc.product.storage.domain.enums.StorageProvider;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.SchoolFixture;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

@DisplayName("리크루팅 V2 지원하기")
@TestPropertySource(properties = "app.recruiting.submission.applicant-lock-timeout=300ms")
class RecruitingApplicationV2ApiIntegrationTest extends IntegrationTestSupport {

    private static final String ELIGIBILITY_PATH = "/api/v2/recruiting/applications/eligibility";
    private static final String FORM_PATH = "/api/v2/recruiting/notices/{noticeId}/application-form";
    private static final String SUBMIT_PATH = "/api/v2/recruiting/applications";
    private static final String PORTFOLIO_UPLOAD_PATH = "/api/v2/recruiting/applications/portfolio-uploads";
    private static final String PORTFOLIO_CONFIRM_PATH = PORTFOLIO_UPLOAD_PATH + "/{fileId}/confirmation";
    private static final long PORTFOLIO_SIZE = 1_048_576L;
    private static final LocalDateTime PORTFOLIO_URL_EXPIRES_AT = LocalDateTime.of(2026, 12, 29, 15, 0);
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final Long FORM_OWNER_ID = 9001L;
    private static final String TOKEN = "recruiting-apply-token";
    private static final String MEMBER_EMAIL = "applicant@test.com";
    private static final String MEMBER_NAME = "김회원";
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
    private GetFormResponseUseCase getFormResponseUseCase;
    @Autowired
    private LoadRecruitingApplicationPort loadApplicationPort;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private GetRecruitingApplicationInterviewAvailabilityUseCase interviewAvailabilityUseCase;
    @Autowired
    private RefreshMaintenanceStateUseCase refreshMaintenanceStateUseCase;
    @Autowired
    private LockRecruitingApplicantPort lockApplicantPort;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private MeterRegistry meterRegistry;
    @Autowired
    private LoadFileMetadataPort loadFileMetadataPort;
    @Autowired
    private SaveFileMetadataPort saveFileMetadataPort;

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
            .andExpect(jsonPath("$.result.serverTime").isNotEmpty())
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
    @DisplayName("지원서를 제출하면 201과 함께 회원 이름·이메일, 제출 시각, 답변을 담은 제출 지원서를 남긴다")
    void submitsApplication() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));
        Instant before = clock.instant();

        // when
        String body = perform(submitRequest(fixture, List.of(
            answer(fixture.commonQuestionId(), "자기소개 답", null),
            answer(fixture.scheduleQuestionId(), null, List.of(fixture.firstInterviewSlot())),
            answer(fixture.trackQuestionId(), "웹 경험 답", null)
        )), memberId)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.result.applicationState").value("SUBMITTED"))
            .andExpect(jsonPath("$.result.appliedTrack").value(TRACK.name()))
            .andReturn().getResponse().getContentAsString();

        // then
        Long applicationId = objectMapper.readTree(body).path("result").path("applicationId").asLong();
        RecruitingApplication application = loadApplicationPort.getById(applicationId);
        assertThat(application.getStatus()).isEqualTo(RecruitingApplicationStatus.SUBMITTED);
        assertThat(application.getApplicantEmail()).isEqualTo(MEMBER_EMAIL);
        assertThat(application.getApplicantName()).isEqualTo(MEMBER_NAME);
        assertThat(application.getSecondChoice()).isNull();
        assertThat(application.getSubmittedAt()).isBetween(before, clock.instant());
        assertThat(application.getClientRequestedAt()).isNull();
        FormResponseWithAnswersInfo response = formResponseOf(application);
        assertThat(response.status()).isEqualTo(FormResponseStatus.SUBMITTED);
        assertThat(response.answers())
            .extracting(AnswerInfo::questionId)
            .containsExactlyInAnyOrder(
                fixture.commonQuestionId(),
                fixture.scheduleQuestionId(),
                fixture.trackQuestionId()
            );
    }

    @Test
    @DisplayName("제출한 지원서의 면접 가능 시간을 면접 쪽 조회 포트로 그대로 읽는다")
    void interviewAvailabilityPortReadsSubmittedTimes() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));
        Instant secondSlot = fixture.firstInterviewSlot().plus(Duration.ofMinutes(30));
        String body = perform(submitRequest(fixture, List.of(
            answer(fixture.commonQuestionId(), "자기소개 답", null),
            answer(fixture.scheduleQuestionId(), null, List.of(fixture.firstInterviewSlot(), secondSlot)),
            answer(fixture.trackQuestionId(), "웹 경험 답", null)
        )), memberId)
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        Long applicationId = objectMapper.readTree(body).path("result").path("applicationId").asLong();

        // when
        RecruitingInterviewAvailabilityInfo availability =
            interviewAvailabilityUseCase.getByApplicationId(applicationId);

        // then
        assertThat(availability.roundId()).isEqualTo(fixture.noticeId());
        assertThat(availability.availableTimes()).containsExactly(fixture.firstInterviewSlot(), secondSlot);
    }

    @Test
    @DisplayName("접수 종료 몇 초 뒤 도착한 제출은 받고 누른 시각을 남기지만, 지원 가능 여부 조회는 바로 마감으로 답한다")
    void acceptsSubmissionWithinClosingGrace() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(7)).minusSeconds(5));
        Instant clientRequestedAt = now.minusSeconds(6).plusMillis(123);
        Instant before = clock.instant();

        // when
        String eligibility = perform(
            get(ELIGIBILITY_PATH).param("noticeId", String.valueOf(fixture.noticeId())),
            memberId
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canApply").value(false))
            .andExpect(jsonPath("$.result.reasons[0]").value("APPLICATION_CLOSED"))
            .andReturn().getResponse().getContentAsString();
        assertThat(Instant.parse(objectMapper.readTree(eligibility).path("result").path("serverTime").asText()))
            .isBetween(before.truncatedTo(ChronoUnit.MILLIS), clock.instant());
        String body = perform(submitRequest(fixture, requiredAnswers(fixture), clientRequestedAt), memberId)
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();

        // then
        Long applicationId = objectMapper.readTree(body).path("result").path("applicationId").asLong();
        RecruitingApplication application = loadApplicationPort.getById(applicationId);
        assertThat(application.getClientRequestedAt()).isEqualTo(clientRequestedAt);
        assertThat(application.getSubmittedAt()).isAfter(fixture.notice().getRound().getDocumentEndAt());
    }

    @Test
    @DisplayName("유예가 지나 도착한 제출은 마감 전에 눌렀다는 시각을 보내도 409 RECRUITING-0332다")
    void rejectsSubmissionAfterClosingGraceRegardlessOfClientTime() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(7)).minusSeconds(40));
        Instant clientRequestedAt = fixture.notice().getRound().getDocumentEndAt().minus(Duration.ofHours(1));

        // when & then
        perform(submitRequest(fixture, requiredAnswers(fixture), clientRequestedAt), memberId)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RECRUITING-0332"));
        assertThat(loadApplicationPort.listByGisuIdAndApplicant(gisu.getId(), memberId, MEMBER_EMAIL)).isEmpty();
    }

    @Test
    @DisplayName("정규 모집 불합격이 발표된 뒤에도 같은 기수 추가 모집에는 지원할 수 없고 409 RECRUITING-0303이다")
    void rejectedApplicantCannotApplyToAdditionalRoundOfSameGisu() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture regular = saveNotice(now.minus(Duration.ofDays(30)));
        RecruitingApplication rejected = saveSubmittedApplication(regular.notice(), memberId);
        rejected.failDocument(FORM_OWNER_ID, "서류 불합격");
        saveApplicationPort.save(rejected);
        RecruitingRound additionalRound = RecruitingRound.createAdditional(
            regular.notice().getRound().getSeason(),
            1,
            "11기 추가모집 1차"
        );
        NoticeFixture additional = saveNotice(additionalRound, now.minus(Duration.ofDays(1)));

        // when & then
        perform(get(ELIGIBILITY_PATH).param("noticeId", String.valueOf(additional.noticeId())), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canApply").value(false))
            .andExpect(jsonPath("$.result.reasons.length()").value(1))
            .andExpect(jsonPath("$.result.reasons[0]").value("ACTIVE_IN_GISU"));
        perform(submitRequest(additional, requiredAnswers(additional)), memberId)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RECRUITING-0303"));
        assertThat(loadApplicationPort.listByGisuIdAndApplicant(gisu.getId(), memberId, MEMBER_EMAIL))
            .extracting(RecruitingApplication::getId)
            .containsExactly(rejected.getId());
    }

    @Test
    @DisplayName("제출한 지원자가 유예 뒤 다시 내면 마감이 아니라 409 RECRUITING-0301이다")
    void resubmissionAfterClosingGraceIsAlreadyApplied() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(7)).minusSeconds(40));
        saveSubmittedApplication(fixture.notice(), memberId);

        // when & then
        perform(submitRequest(fixture, requiredAnswers(fixture)), memberId)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RECRUITING-0301"));
    }

    @Test
    @DisplayName("누른 시각이 도착 시각과 하루 넘게 차이 나면 남기지 않고 제출은 받는다")
    void dropsImplausibleClientRequestedAt() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));

        // when
        String body = perform(
            submitRequest(fixture, requiredAnswers(fixture), Instant.parse("+200000-01-01T00:00:00Z")),
            memberId
        )
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();

        // then
        Long applicationId = objectMapper.readTree(body).path("result").path("applicationId").asLong();
        assertThat(loadApplicationPort.getById(applicationId).getClientRequestedAt()).isNull();
    }

    @Test
    @DisplayName("운영진 작업이 락을 대기 시간보다 오래 쥐면 409 RECRUITING-0322이고 서버 탓 실패로 센다")
    void countsLockTimeoutAsServerFault() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));
        double failuresBefore = lockTimeoutFailures();
        CountDownLatch staffLocked = new CountDownLatch(1);
        CountDownLatch submitted = new CountDownLatch(1);
        ExecutorService staff = Executors.newSingleThreadExecutor();
        Future<?> staffWork = staff.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
            status -> {
                lockApplicantPort.lockByGisuAndApplicant(gisu.getId(), memberId, List.of(MEMBER_EMAIL));
                staffLocked.countDown();
                awaitQuietly(submitted);
            }
        ));

        try {
            staffLocked.await();

            // when & then
            perform(submitRequest(fixture, requiredAnswers(fixture)), memberId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RECRUITING-0322"));
        } finally {
            submitted.countDown();
            staffWork.get();
            staff.shutdownNow();
        }
        assertThat(lockTimeoutFailures()).isEqualTo(failuresBefore + 1);
        assertThat(loadApplicationPort.listByGisuIdAndApplicant(gisu.getId(), memberId, MEMBER_EMAIL)).isEmpty();
    }

    @Test
    @DisplayName("마감된 공고에 제출하면 409 RECRUITING-0332를 응답한다")
    void submitToClosedNoticeIsConflict() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(30)));

        // when & then
        perform(submitRequest(fixture, requiredAnswers(fixture)), memberId)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RECRUITING-0332"));
    }

    @Test
    @DisplayName("필수 문항을 빠뜨리면 400을 응답하고 지원서·form 응답을 하나도 남기지 않는다")
    void missingRequiredAnswerLeavesNothing() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));

        // when
        perform(submitRequest(fixture, List.of(answer(fixture.commonQuestionId(), "자기소개 답", null))), memberId)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("FORM-0010"));

        // then
        assertThat(loadApplicationPort.listByGisuIdAndApplicant(gisu.getId(), memberId, MEMBER_EMAIL)).isEmpty();
        assertThat(getFormResponseUseCase.listByFormId(fixture.notice().getFormId())).isEmpty();
    }

    @Test
    @DisplayName("면접 가능 시간에 빈 값이 있으면 요청 검증에서 400을 응답하고 아무것도 남기지 않는다")
    void nullInterviewTimeIsBadRequest() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));
        Map<String, Object> nullTime = Map.of(
            "questionId", fixture.scheduleQuestionId(),
            "times", Collections.singletonList(null)
        );

        // when
        perform(submitRequest(fixture, List.of(
            answer(fixture.commonQuestionId(), "자기소개 답", null),
            nullTime,
            answer(fixture.trackQuestionId(), "웹 경험 답", null)
        )), memberId)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("COMMON-400"));

        // then
        assertThat(loadApplicationPort.listByGisuIdAndApplicant(gisu.getId(), memberId, MEMBER_EMAIL)).isEmpty();
        assertThat(getFormResponseUseCase.listByFormId(fixture.notice().getFormId())).isEmpty();
    }

    @Test
    @DisplayName("로그인하지 않으면 지원하기 API 모두 401을 응답한다")
    void anonymousRequestIsUnauthorized() throws Exception {
        // when & then
        mockMvc.perform(get(ELIGIBILITY_PATH).param("noticeId", "1")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(FORM_PATH, 1L)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(SUBMIT_PATH).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("지원할 수 있는 회원은 포트폴리오 PDF 업로드 URL을 받고, 올린 뒤 완료하면 본인 포트폴리오 파일로 등록된다")
    void preparesAndConfirmsPortfolioUpload() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));
        String storageKey = givenPortfolioStorage();

        // when
        String body = perform(portfolioUploadRequest(fixture.noticeId(), "application/pdf", PORTFOLIO_SIZE), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.uploadUrl").value("https://example.com/upload"))
            .andExpect(jsonPath("$.result.uploadMethod").value("PUT"))
            .andExpect(jsonPath("$.result.expiresAt")
                .value(PORTFOLIO_URL_EXPIRES_AT.atZone(ZoneId.systemDefault()).toInstant().toString()))
            .andReturn().getResponse().getContentAsString();
        String fileId = objectMapper.readTree(body).path("result").path("fileId").asText();
        given(storagePort.findObjectInfoByStorageKey(storageKey))
            .willReturn(Optional.of(StorageObjectInfo.of(storageKey, PORTFOLIO_SIZE, "application/pdf")));
        perform(put(PORTFOLIO_CONFIRM_PATH, fileId), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.fileId").value(fileId));

        // then
        FileMetadata file = loadFileMetadataPort.findByFileId(fileId).orElseThrow();
        assertThat(file.getCategory()).isEqualTo(FileCategory.PORTFOLIO);
        assertThat(file.getUploadedMemberId()).isEqualTo(memberId);
        assertThat(file.isUploaded()).isTrue();
    }

    @Test
    @DisplayName("마감된 공고에는 포트폴리오 업로드 URL을 주지 않고 409 RECRUITING-0332를 응답한다")
    void rejectsPortfolioUploadForClosedNotice() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(30)));

        // when & then
        perform(portfolioUploadRequest(fixture.noticeId(), "application/pdf", PORTFOLIO_SIZE), memberId)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RECRUITING-0332"));
    }

    @Test
    @DisplayName("이미 지원한 공고에는 포트폴리오 업로드 URL을 주지 않고 409 RECRUITING-0301을 응답한다")
    void rejectsPortfolioUploadAfterApplying() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));
        saveSubmittedApplication(fixture.notice(), memberId);

        // when & then
        perform(portfolioUploadRequest(fixture.noticeId(), "application/pdf", PORTFOLIO_SIZE), memberId)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RECRUITING-0301"));
    }

    @Test
    @DisplayName("PDF가 아니면 400 COMMON-400, 200MB를 넘으면 400 STORAGE-0005로 거절한다")
    void rejectsPortfolioThatIsNotSmallPdf() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));

        // when & then
        perform(portfolioUploadRequest(fixture.noticeId(), "image/png", PORTFOLIO_SIZE), memberId)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("COMMON-400"));
        perform(portfolioUploadRequest(fixture.noticeId(), "application/pdf", 200L * 1024 * 1024 + 1), memberId)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("STORAGE-0005"));
    }

    @Test
    @DisplayName("파일 이름이 255자를 넘으면 400 COMMON-400으로 거절한다")
    void rejectsTooLongPortfolioFileName() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));
        String fileName = "a".repeat(252) + ".pdf";

        // when & then
        perform(portfolioUploadRequest(fixture.noticeId(), fileName, "application/pdf", PORTFOLIO_SIZE), memberId)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("COMMON-400"));
    }

    @Test
    @DisplayName("다른 회원이 준비한 포트폴리오 파일은 업로드 완료로 등록하지 못하고 403 STORAGE-0016을 응답한다")
    void rejectsConfirmingOthersPortfolio() throws Exception {
        // given
        Long ownerId = memberOf(school.getId());
        Long otherId = saveMemberPort.save(Member.create("다른회원", "다른", "other@test.com", school.getId(), null))
            .getId();
        String fileId = savePendingPortfolio(ownerId);

        // when & then
        perform(put(PORTFOLIO_CONFIRM_PATH, fileId), otherId)
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("STORAGE-0016"));
    }

    @Test
    @DisplayName("포트폴리오 답에 링크와 파일을 함께 보내면 400 RECRUITING-0335로 거절하고 지원서를 남기지 않는다")
    void rejectsPortfolioAnswerWithLinkAndFile() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        NoticeFixture fixture = saveNotice(now.minus(Duration.ofDays(1)));
        Map<String, Object> linkAndFile = Map.of(
            "questionId", fixture.trackQuestionId(),
            "textValue", "https://example.com/portfolio",
            "fileIds", List.of("portfolio-file")
        );

        // when & then
        perform(submitRequest(fixture, List.of(
            answer(fixture.commonQuestionId(), "자기소개 답", null),
            linkAndFile
        )), memberId)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("RECRUITING-0335"));
        assertThat(loadApplicationPort.listByGisuIdAndApplicant(gisu.getId(), memberId, MEMBER_EMAIL)).isEmpty();
    }

    private String givenPortfolioStorage() {
        String storageKey = "private/portfolio/prepared.pdf";
        given(storagePort.generateStorageKey(eq(FileCategory.PORTFOLIO), anyString(), eq("pdf")))
            .willReturn(storageKey);
        given(storagePort.generateUploadUrl(eq(storageKey), eq("application/pdf"), eq(PORTFOLIO_SIZE), anyLong()))
            .willReturn(new FileUploadInfo(null, "https://example.com/upload", "PUT", Map.of(),
                PORTFOLIO_URL_EXPIRES_AT));
        return storageKey;
    }

    private String savePendingPortfolio(Long memberId) {
        String fileId = "portfolio-" + memberId;
        saveFileMetadataPort.save(FileMetadata.builder()
            .fileId(fileId)
            .originalFileName("portfolio.pdf")
            .category(FileCategory.PORTFOLIO)
            .storageProvider(StorageProvider.AWS_S3)
            .storageKey("private/portfolio/" + fileId + ".pdf")
            .contentType("application/pdf")
            .fileSize(PORTFOLIO_SIZE)
            .uploadedMemberId(memberId)
            .build());
        return fileId;
    }

    private MockHttpServletRequestBuilder portfolioUploadRequest(Long noticeId, String contentType, long fileSize)
        throws Exception {
        return portfolioUploadRequest(noticeId, "포트폴리오.pdf", contentType, fileSize);
    }

    private MockHttpServletRequestBuilder portfolioUploadRequest(
        Long noticeId, String fileName, String contentType, long fileSize
    ) throws Exception {
        return post(PORTFOLIO_UPLOAD_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of(
                "noticeId", noticeId,
                "fileName", fileName,
                "contentType", contentType,
                "fileSize", fileSize
            )));
    }

    private Long memberOf(Long schoolId) {
        return saveMemberPort.save(Member.create(MEMBER_NAME, "지원자", MEMBER_EMAIL, schoolId, null)).getId();
    }

    /**
     * 실제 폼으로 만든 공고: 공통 섹션(필수 단답 + 면접 가능 시간), 지원 파트 섹션(필수 장문), 다른 파트 섹션(장문).
     * 면접 기간은 서류 마감 사흘 뒤부터 이틀(한국 시간 자정 기준)이다.
     */
    private NoticeFixture saveNotice(Instant documentStartAt) {
        RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), school.getId()));
        return saveNotice(RecruitingRound.createRegular(season, "11기 본모집"), documentStartAt);
    }

    private NoticeFixture saveNotice(RecruitingRound round, Instant documentStartAt) {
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
        round.updateConfiguration(RecruitingRoundConfiguration.of(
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
        ), false);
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
            )
        );
        application.submit(memberId);
        return saveApplicationPort.save(application);
    }

    private MockHttpServletRequestBuilder submitRequest(NoticeFixture fixture, List<Map<String, Object>> answers)
        throws Exception {
        return submitRequest(fixture, answers, null);
    }

    private MockHttpServletRequestBuilder submitRequest(
        NoticeFixture fixture,
        List<Map<String, Object>> answers,
        Instant clientRequestedAt
    ) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of(
            "noticeId", fixture.noticeId(),
            "firstChoice", TRACK.name(),
            "answers", answers
        ));
        if (clientRequestedAt != null) {
            body.put("clientRequestedAt", clientRequestedAt.toString());
        }
        return post(SUBMIT_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(body));
    }

    private double lockTimeoutFailures() {
        Counter counter = meterRegistry.find("recruiting.application.submit.failures")
            .tag("code", "RECRUITING-0322")
            .counter();
        return counter == null ? 0 : counter.count();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static List<Map<String, Object>> requiredAnswers(NoticeFixture fixture) {
        return List.of(
            answer(fixture.commonQuestionId(), "자기소개 답", null),
            answer(fixture.trackQuestionId(), "웹 경험 답", null)
        );
    }

    private static Map<String, Object> answer(Long questionId, String textValue, List<Instant> times) {
        return times == null
            ? Map.of("questionId", questionId, "textValue", textValue)
            : Map.of("questionId", questionId, "times", times.stream().map(Instant::toString).toList());
    }

    private FormResponseWithAnswersInfo formResponseOf(RecruitingApplication application) {
        return getFormResponseUseCase.findResponseWithAnswers(application.getFormResponseId()).orElseThrow();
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
