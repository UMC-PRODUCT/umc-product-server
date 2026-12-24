package com.umc.product.recruiting.adapter.in.web.v2;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.application.port.in.command.ManageFormResponseUseCase;
import com.umc.product.form.application.port.in.command.ManageFormSectionUseCase;
import com.umc.product.form.application.port.in.command.ManageFormUseCase;
import com.umc.product.form.application.port.in.command.ManageQuestionUseCase;
import com.umc.product.form.application.port.in.command.dto.AnswerCommand;
import com.umc.product.form.application.port.in.command.dto.CreateDraftFormCommand;
import com.umc.product.form.application.port.in.command.dto.CreateDraftFormResponseCommand;
import com.umc.product.form.application.port.in.command.dto.CreateFormSectionCommand;
import com.umc.product.form.application.port.in.command.dto.CreateQuestionCommand;
import com.umc.product.form.application.port.in.command.dto.PublishFormCommand;
import com.umc.product.form.application.port.in.command.dto.UpdateDraftFormResponseCommand;
import com.umc.product.form.domain.enums.QuestionType;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.application.port.out.SaveMemberPort;
import com.umc.product.member.domain.Member;
import com.umc.product.organization.application.port.in.command.ManageSchoolParticipationUseCase;
import com.umc.product.organization.application.port.out.command.SaveChapterSchoolPort;
import com.umc.product.organization.application.port.out.command.SaveGisuPort;
import com.umc.product.organization.application.port.out.command.SaveSchoolPort;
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
import com.umc.product.storage.application.port.out.SaveFileMetadataPort;
import com.umc.product.storage.domain.FileMetadata;
import com.umc.product.storage.domain.enums.FileCategory;
import com.umc.product.storage.domain.enums.StorageProvider;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.ChapterFixture;
import com.umc.product.support.fixture.SchoolFixture;

@DisplayName("리크루팅 V2 내 지원서")
class RecruitingMyApplicationV2ApiIntegrationTest extends IntegrationTestSupport {

    private static final String LIST_PATH = "/api/v2/recruiting/applications";
    private static final String DETAIL_PATH = "/api/v2/recruiting/applications/{applicationId}";
    private static final String ANSWERS_PATH = "/api/v2/recruiting/applications/{applicationId}/answers";
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final String TOKEN = "recruiting-my-application-token";
    private static final Long FORM_OWNER_ID = 9001L;
    private static final Long OPERATOR_ID = 9002L;
    private static final Long MISSING_SCHOOL_ID = 987_654_321L;
    private static final ChallengerTrack TRACK = ChallengerTrack.WEB_PRODUCT_ENGINEER;
    private static final ChallengerTrack OTHER_TRACK = ChallengerTrack.PLAN;
    private static final String LOGO_URL = "https://example.com/released-school-logo.png";

    @Autowired
    private Clock clock;
    @Autowired
    private SchoolFixture schoolFixture;
    @Autowired
    private ChapterFixture chapterFixture;
    @Autowired
    private SaveSchoolPort saveSchoolPort;
    @Autowired
    private SaveChapterSchoolPort saveChapterSchoolPort;
    @Autowired
    private ManageSchoolParticipationUseCase manageSchoolParticipationUseCase;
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
    private ManageFormResponseUseCase manageFormResponseUseCase;
    @Autowired
    private SaveFileMetadataPort saveFileMetadataPort;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private RefreshMaintenanceStateUseCase refreshMaintenanceStateUseCase;

    private Instant now;
    private Gisu gisu;
    private long sequence;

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
    }

    @Test
    @DisplayName("로그인하지 않으면 내 지원서 경로는 모두 401이다")
    void requiresLogin() throws Exception {
        mockMvc.perform(get(LIST_PATH)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(DETAIL_PATH, 1L)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(ANSWERS_PATH, 1L)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("목록은 기수·학교와 상관없이 내가 제출한 지원서만 최신순으로 주고, 학교는 지원한 회차의 학교다")
    void listsOwnSubmittedApplicationsNewestFirst() throws Exception {
        // given: 회원은 지원한 두 학교가 아닌 다른 학교로 옮겼고, 지금 기수 학교는 기수 참여와 지부 배정이 풀렸다.
        Long memberId = memberOf("me@test.com", schoolFixture.학교("전학 간 대학교").getId());
        Long otherMemberId = memberOf("other@test.com", null);
        School releasedSchool = participationReleasedSchool("참여 해제 대학교");
        Gisu pastGisu = pastGisu();
        School pastSchool = schoolFixture.학교("지난 기수 대학교");

        Instant openedAt = now.minus(Duration.ofDays(1));
        RecruitingApplicationForm currentNotice = saveNotice(gisu, releasedSchool.getId(), openedAt);
        RecruitingApplicationForm pastNotice = saveNotice(pastGisu, pastSchool.getId(), pastGisu.getStartAt());
        RecruitingApplicationForm draftNotice = saveNotice(gisu, schoolFixture.학교().getId(), openedAt);
        RecruitingApplicationForm cancelledNotice = saveNotice(gisu, schoolFixture.학교().getId(), openedAt);

        RecruitingApplication current = saveApplication(
            submitted(currentNotice, memberId, now.minus(Duration.ofHours(1))));
        RecruitingApplication pastFailed = submitted(
            pastNotice, memberId, pastGisu.getStartAt().plus(Duration.ofDays(1)));
        pastFailed.assignInterview(OPERATOR_ID, null);
        pastFailed.failFinal(OPERATOR_ID, null);
        pastFailed = saveApplication(pastFailed);
        saveApplication(draft(draftNotice, memberId));
        RecruitingApplication cancelled = submitted(cancelledNotice, memberId, now.minus(Duration.ofMinutes(30)));
        cancelled.cancel(memberId, "철회");
        saveApplication(cancelled);
        saveApplication(submitted(currentNotice, otherMemberId, now.minus(Duration.ofMinutes(10))));

        // when & then
        perform(get(LIST_PATH), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.applications.length()").value(2))
            .andExpect(jsonPath("$.result.applications[0].applicationId").value(String.valueOf(current.getId())))
            .andExpect(jsonPath("$.result.applications[0].result").value("PENDING"))
            .andExpect(jsonPath("$.result.applications[0].noticeStatus").value("OPEN"))
            .andExpect(jsonPath("$.result.applications[0].notice.noticeId")
                .value(String.valueOf(currentNotice.getRound().getId())))
            .andExpect(jsonPath("$.result.applications[0].notice.schoolName").value("참여 해제 대학교"))
            .andExpect(jsonPath("$.result.applications[0].notice.schoolLogoImageUrl").value(LOGO_URL))
            .andExpect(jsonPath("$.result.applications[1].applicationId").value(String.valueOf(pastFailed.getId())))
            .andExpect(jsonPath("$.result.applications[1].result").value("REJECTED"))
            .andExpect(jsonPath("$.result.applications[1].noticeStatus").value("CLOSED"))
            .andExpect(jsonPath("$.result.applications[1].notice.schoolName").value("지난 기수 대학교"));
        perform(get(DETAIL_PATH, current.getId()), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.notice.schoolName").value("참여 해제 대학교"))
            .andExpect(jsonPath("$.result.notice.schoolLogoImageUrl").value(LOGO_URL));
    }

    @Test
    @DisplayName("제출한 지원서가 없으면 빈 목록이다")
    void listsNothingWithoutSubmittedApplication() throws Exception {
        // given
        Long memberId = memberOf("me@test.com", null);

        // when & then
        perform(get(LIST_PATH), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.applications.length()").value(0));
    }

    @Test
    @DisplayName("지난 기수 마감 회차의 최종 합격 지원서는 최종 발표 뒤 ACCEPTED·CLOSED와 공고 본문, 1지망 파트를 준다")
    void showsAcceptedApplicationOfPastRound() throws Exception {
        // given
        Long memberId = memberOf("me@test.com", null);
        Gisu pastGisu = pastGisu();
        RecruitingApplicationForm notice = saveNotice(pastGisu, schoolFixture.학교("지난 기수 대학교").getId(),
            pastGisu.getStartAt());
        RecruitingApplication passed = submitted(notice, memberId, pastGisu.getStartAt().plus(Duration.ofDays(1)));
        passed.assignInterview(OPERATOR_ID, null);
        passed.passFinal(OPERATOR_ID, null, TRACK);
        passed = saveApplication(passed);

        // when & then
        perform(get(DETAIL_PATH, passed.getId()), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.applicationId").value(String.valueOf(passed.getId())))
            .andExpect(jsonPath("$.result.appliedTrack").value(TRACK.name()))
            .andExpect(jsonPath("$.result.result").value("ACCEPTED"))
            .andExpect(jsonPath("$.result.noticeStatus").value("CLOSED"))
            .andExpect(jsonPath("$.result.notice.noticeId").value(String.valueOf(notice.getRound().getId())))
            .andExpect(jsonPath("$.result.notice.schoolName").value("지난 기수 대학교"))
            .andExpect(jsonPath("$.result.notice.announcement").value("공고 본문"));
    }

    @Test
    @DisplayName("서류 발표 뒤 최종 발표 전에는 최종 합격 판정이 나 있어도 DOCUMENT_PASSED만 준다")
    void showsDocumentPassedUntilFinalResultIsPublished() throws Exception {
        // given
        Long memberId = memberOf("me@test.com", null);
        RecruitingApplicationForm notice = saveNotice(gisu, schoolFixture.학교().getId(), now.minus(Duration.ofDays(10)));
        RecruitingApplication judged = submitted(notice, memberId, now.minus(Duration.ofDays(5)));
        judged.assignInterview(OPERATOR_ID, null);
        judged.passFinal(OPERATOR_ID, null, TRACK);
        judged = saveApplication(judged);

        // when & then
        perform(get(LIST_PATH), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.applications[0].result").value("DOCUMENT_PASSED"));
        perform(get(DETAIL_PATH, judged.getId()), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.result").value("DOCUMENT_PASSED"));
    }

    @Test
    @DisplayName("다른 회원의 지원서는 404 RECRUITING-0004다")
    void hidesApplicationOfAnotherMember() throws Exception {
        // given
        Long memberId = memberOf("me@test.com", null);
        Long otherMemberId = memberOf("other@test.com", null);
        RecruitingApplicationForm notice = saveNotice(gisu, schoolFixture.학교().getId(), now.minus(Duration.ofDays(1)));
        RecruitingApplication others = saveApplication(
            submitted(notice, otherMemberId, now.minus(Duration.ofHours(1))));

        // when & then
        perform(get(DETAIL_PATH, others.getId()), memberId)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("RECRUITING-0004"));
    }

    @Test
    @DisplayName("답변은 공통·지원 파트 섹션의 답한 문항만, 필수 여부와 첨부 파일 이름·주소, 고른 면접 시각, 지금 회차 면접 칸을 준다")
    void showsSubmittedAnswersOfAppliedSections() throws Exception {
        // given
        Long memberId = memberOf("me@test.com", null);
        School releasedSchool = participationReleasedSchool("참여 해제 대학교");
        AnswerNotice fixture = saveAnswerNotice(releasedSchool.getId(), now.minus(Duration.ofDays(1)));
        String fileId = saveUploadedFile(memberId, "portfolio.pdf", "https://example.com/portfolio.pdf");
        Instant firstSlot = fixture.firstInterviewSlot();
        Instant laterSlot = firstSlot.plus(Duration.ofHours(1));
        Long formResponseId = saveFormResponse(fixture.notice().getFormId(), memberId, List.of(
            AnswerCommand.builder().questionId(fixture.nameQuestionId()).textValue("김지원").build(),
            AnswerCommand.builder().questionId(fixture.scheduleQuestionId())
                .times(List.of(laterSlot, firstSlot)).build(),
            AnswerCommand.builder().questionId(fixture.trackQuestionId()).textValue("웹 경험 답").build(),
            AnswerCommand.builder().questionId(fixture.fileQuestionId()).fileIds(List.of(fileId)).build(),
            AnswerCommand.builder().questionId(fixture.otherTrackQuestionId()).textValue("다른 파트 답").build()
        ));
        RecruitingApplication application = saveApplication(
            submitted(fixture.notice(), memberId, formResponseId, now.minus(Duration.ofHours(1))));

        // when & then
        perform(get(ANSWERS_PATH, application.getId()), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.applicationId").value(String.valueOf(application.getId())))
            .andExpect(jsonPath("$.result.schoolName").value("참여 해제 대학교"))
            .andExpect(jsonPath("$.result.schoolLogoImageUrl").value(LOGO_URL))
            .andExpect(jsonPath("$.result.appliedTrack").value(TRACK.name()))
            .andExpect(jsonPath("$.result.interviewSlots[0]").value(firstSlot.toString()))
            .andExpect(jsonPath("$.result.sections.length()").value(2))
            .andExpect(jsonPath("$.result.sections[0].type").value("COMMON"))
            .andExpect(jsonPath("$.result.sections[0].questions[0].answer.text").value("김지원"))
            .andExpect(jsonPath("$.result.sections[0].questions[0].required").value(true))
            .andExpect(jsonPath("$.result.sections[0].questions[1].required").value(false))
            .andExpect(jsonPath("$.result.sections[0].questions[1].answer.times[0]").value(firstSlot.toString()))
            .andExpect(jsonPath("$.result.sections[0].questions[1].answer.times[1]").value(laterSlot.toString()))
            .andExpect(jsonPath("$.result.sections[1].track").value(TRACK.name()))
            .andExpect(jsonPath("$.result.sections[1].questions[0].answer.text").value("웹 경험 답"))
            .andExpect(jsonPath("$.result.sections[1].questions[1].answer.files[0].fileId").value(fileId))
            .andExpect(jsonPath("$.result.sections[1].questions[1].answer.files[0].fileName").value("portfolio.pdf"))
            .andExpect(jsonPath("$.result.sections[1].questions[1].answer.files[0].fileUrl")
                .value("https://example.com/portfolio.pdf"))
            .andExpect(jsonPath("$.result.sections[1].questions[1].answer.files[0].deleted").value(false));
    }

    @Test
    @DisplayName("지원한 학교의 행 자체가 없으면 학교 이름·로고만 null로 두고 목록과 상세를 200으로 준다")
    void keepsApplicationWhenSchoolRowIsGone() throws Exception {
        // given
        Long memberId = memberOf("me@test.com", null);
        RecruitingApplicationForm notice = saveNotice(gisu, MISSING_SCHOOL_ID, now.minus(Duration.ofDays(1)));
        RecruitingApplication application = saveApplication(
            submitted(notice, memberId, now.minus(Duration.ofHours(1))));

        // when & then
        perform(get(LIST_PATH), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.applications.length()").value(1))
            .andExpect(jsonPath("$.result.applications[0].notice.schoolName").value(nullValue()))
            .andExpect(jsonPath("$.result.applications[0].notice.schoolLogoImageUrl").value(nullValue()));
        perform(get(DETAIL_PATH, application.getId()), memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.notice.title").value("11기 본모집"))
            .andExpect(jsonPath("$.result.notice.schoolName").value(nullValue()));
    }

    private Long memberOf(String email, Long schoolId) {
        return saveMemberPort.save(Member.create("김회원", "지원자", email, schoolId, null)).getId();
    }

    private Gisu pastGisu() {
        return saveGisuPort.save(Gisu.create(
            1501L,
            now.minus(Duration.ofDays(2000)),
            now.minus(Duration.ofDays(1800)),
            false
        ));
    }

    /**
     * 로고가 있는 학교를 지금 기수 지부에 배정(기수 참여 행도 함께 생김)한 뒤 배정과 참여를 모두 푼다(조직 탭에서 학교를 뺀 상태).
     */
    private School participationReleasedSchool(String name) {
        School school = schoolFixture.지부에_소속된_학교(name, chapterFixture.지부(gisu, "해제 지부"));
        school.updateLogoImageId(saveUploadedFile(OPERATOR_ID, "logo.png", LOGO_URL));
        School saved = saveSchoolPort.save(school);
        new TransactionTemplate(transactionManager).executeWithoutResult(
            status -> saveChapterSchoolPort.deleteAllBySchoolIds(List.of(saved.getId())));
        manageSchoolParticipationUseCase.remove(gisu.getId(), saved.getId());
        return saved;
    }

    private String saveUploadedFile(Long memberId, String fileName, String accessUrl) {
        String fileId = "file-" + (++sequence);
        String key = "private/recruiting/" + fileId;
        FileMetadata metadata = FileMetadata.builder()
            .fileId(fileId)
            .originalFileName(fileName)
            .category(FileCategory.PORTFOLIO)
            .storageProvider(StorageProvider.AWS_S3)
            .storageKey(key)
            .contentType("application/octet-stream")
            .fileSize(100L)
            .uploadedMemberId(memberId)
            .build();
        metadata.markAsUploaded();
        saveFileMetadataPort.save(metadata);
        given(storagePort.generateAccessUrl(eq(key), anyLong())).willReturn(accessUrl);
        return fileId;
    }

    /**
     * 면접이 있는 정규 회차 공고. 서류 접수는 7일, 면접은 서류 마감 사흘 뒤부터 이틀(한국 시간 자정 기준)이다.
     */
    private RecruitingApplicationForm saveNotice(Gisu targetGisu, Long schoolId, Instant documentStartAt) {
        return saveNotice(targetGisu, schoolId, documentStartAt, 70_000L + (++sequence));
    }

    private RecruitingApplicationForm saveNotice(Gisu targetGisu, Long schoolId, Instant documentStartAt, Long formId) {
        Instant documentEndAt = documentStartAt.plus(Duration.ofDays(7));
        LocalDate interviewDate = interviewDate(documentEndAt);
        Instant interviewStartAt = interviewDate.atStartOfDay(KOREA_ZONE).toInstant();
        Instant interviewEndAt = interviewDate.plusDays(2).atStartOfDay(KOREA_ZONE).toInstant();
        RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(targetGisu.getId(), schoolId));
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
        RecruitingApplicationForm form = RecruitingApplicationForm.create(saveRoundPort.save(round), formId);
        form.publish(List.of(TRACK, OTHER_TRACK));
        return saveApplicationFormPort.save(form);
    }

    private static LocalDate interviewDate(Instant documentEndAt) {
        return LocalDate.ofInstant(documentEndAt, KOREA_ZONE).plusDays(3);
    }

    /**
     * 실제 폼으로 만든 공고: 공통 섹션(이름 + 면접 가능 시간), 지원 파트 섹션(경험 + 포트폴리오 파일), 다른 파트 섹션.
     */
    private AnswerNotice saveAnswerNotice(Long schoolId, Instant documentStartAt) {
        Long formId = manageFormUseCase.createDraft(CreateDraftFormCommand.builder()
            .createdMemberId(FORM_OWNER_ID)
            .title("지원서")
            .isAnonymous(false)
            .allowDuplicateResponses(false)
            .build());
        Long commonSectionId = section(formId, "공통");
        Long nameQuestionId = question(commonSectionId, QuestionType.SHORT_TEXT, "이름", true);
        Long scheduleQuestionId = question(commonSectionId, QuestionType.SCHEDULE, "면접 가능 시간");
        Long trackSectionId = section(formId, "웹 파트");
        Long trackQuestionId = question(trackSectionId, QuestionType.LONG_TEXT, "웹 경험");
        Long fileQuestionId = question(trackSectionId, QuestionType.FILE, "포트폴리오");
        Long otherTrackSectionId = section(formId, "기획 파트");
        Long otherTrackQuestionId = question(otherTrackSectionId, QuestionType.LONG_TEXT, "기획 경험");
        manageFormUseCase.publishForm(PublishFormCommand.builder()
            .formId(formId)
            .requesterMemberId(FORM_OWNER_ID)
            .build());

        RecruitingApplicationForm notice = saveNotice(gisu, schoolId, documentStartAt, formId);
        saveSectionPolicyPort.save(RecruitingFormSectionPolicy.createCommon(notice, commonSectionId));
        saveSectionPolicyPort.save(RecruitingFormSectionPolicy.createTrack(notice, trackSectionId, TRACK));
        saveSectionPolicyPort.save(RecruitingFormSectionPolicy.createTrack(notice, otherTrackSectionId, OTHER_TRACK));
        LocalDate interviewDate = interviewDate(documentStartAt.plus(Duration.ofDays(7)));
        return new AnswerNotice(
            notice,
            nameQuestionId,
            scheduleQuestionId,
            trackQuestionId,
            fileQuestionId,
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

    private Long question(Long sectionId, QuestionType type, String title) {
        return question(sectionId, type, title, false);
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

    private Long saveFormResponse(Long formId, Long memberId, List<AnswerCommand> answers) {
        Long formResponseId = manageFormResponseUseCase.createDraft(CreateDraftFormResponseCommand.builder()
            .formId(formId)
            .respondentMemberId(memberId)
            .build());
        manageFormResponseUseCase.updateDraft(UpdateDraftFormResponseCommand.builder()
            .formResponseId(formResponseId)
            .requesterMemberId(memberId)
            .answers(answers)
            .build());
        return formResponseId;
    }

    private RecruitingApplication draft(RecruitingApplicationForm notice, Long memberId) {
        return draft(notice, memberId, 80_000L + (++sequence));
    }

    private RecruitingApplication draft(RecruitingApplicationForm notice, Long memberId, Long formResponseId) {
        long number = ++sequence;
        return RecruitingApplication.createMemberDraft(
            notice,
            formResponseId,
            memberId,
            RecruitingApplicantProfile.create(
                notice.getRound(),
                "지원자",
                RecruitingApplicantEmail.from("applicant" + number + "@test.com"),
                TRACK,
                null
            )
        );
    }

    private RecruitingApplication submitted(RecruitingApplicationForm notice, Long memberId, Instant submittedAt) {
        return submitted(notice, memberId, 80_000L + (++sequence), submittedAt);
    }

    private RecruitingApplication submitted(
        RecruitingApplicationForm notice,
        Long memberId,
        Long formResponseId,
        Instant submittedAt
    ) {
        RecruitingApplication application = draft(notice, memberId, formResponseId);
        application.submit(memberId, submittedAt, null);
        return application;
    }

    private RecruitingApplication saveApplication(RecruitingApplication application) {
        return saveApplicationPort.save(application);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, Long memberId) throws Exception {
        given(jwtTokenProvider.validateAccessToken(TOKEN)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(memberId);
        given(jwtTokenProvider.getRolesFromAccessToken(TOKEN)).willReturn(List.of());
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN));
    }

    private record AnswerNotice(
        RecruitingApplicationForm notice,
        Long nameQuestionId,
        Long scheduleQuestionId,
        Long trackQuestionId,
        Long fileQuestionId,
        Long otherTrackQuestionId,
        Instant firstInterviewSlot
    ) {
    }
}
