package com.umc.product.test.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.domain.enums.QuestionType;
import com.umc.product.member.application.port.in.command.RegisterEmailMemberUseCase;
import com.umc.product.member.application.port.in.command.dto.TermConsents;
import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.member.domain.MemberSystemRoleType;
import com.umc.product.organization.application.port.in.command.ManageGisuUseCase;
import com.umc.product.organization.application.port.in.command.ManageSchoolUseCase;
import com.umc.product.organization.application.port.in.command.dto.CreateGisuCommand;
import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.recruiting.application.port.in.command.CreateRecruitingRoundUseCase;
import com.umc.product.recruiting.application.port.in.command.CreateRecruitingSeasonUseCase;
import com.umc.product.recruiting.application.port.in.command.UpdateRecruitingRoundStatusUseCase;
import com.umc.product.recruiting.application.port.in.command.UpsertRecruitingApplicationFormUseCase;
import com.umc.product.recruiting.application.port.in.command.dto.CreateRecruitingRoundCommand;
import com.umc.product.recruiting.application.port.in.command.dto.CreateRecruitingSeasonCommand;
import com.umc.product.recruiting.application.port.in.command.dto.RecruitingRoundConfigurationCommand;
import com.umc.product.recruiting.application.port.in.command.dto.RecruitingSeasonTrackQuotaCommand;
import com.umc.product.recruiting.application.port.in.command.dto.UpdateRecruitingRoundStatusCommand;
import com.umc.product.recruiting.application.port.in.command.dto.UpsertRecruitingApplicationFormCommand;
import com.umc.product.recruiting.application.port.in.command.dto.UpsertRecruitingApplicationFormCommand.OptionEntry;
import com.umc.product.recruiting.application.port.in.command.dto.UpsertRecruitingApplicationFormCommand.QuestionEntry;
import com.umc.product.recruiting.application.port.in.command.dto.UpsertRecruitingApplicationFormCommand.SectionEntry;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationFormV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormSectionInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormSectionInfo.Option;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormSectionInfo.Question;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormV2Info;
import com.umc.product.recruiting.domain.enums.RecruitingFormSectionType;
import com.umc.product.recruiting.domain.enums.RecruitingRoundStatus;
import com.umc.product.recruiting.domain.enums.RecruitingRoundType;
import com.umc.product.test.application.port.in.command.CreateSeedMemberSystemRoleUseCase;
import com.umc.product.test.application.port.in.command.SeedRecruitingSubmitUseCase;
import com.umc.product.test.application.port.in.command.dto.CreateSeedMemberSystemRoleCommand;
import com.umc.product.test.application.port.in.command.dto.SeedRecruitingSubmitCommand;
import com.umc.product.test.application.port.in.command.dto.SeedRecruitingSubmitResult;
import com.umc.product.test.application.port.in.command.dto.SeedRecruitingSubmitResult.Questions;

import lombok.RequiredArgsConstructor;

/**
 * 리크루팅 V2 제출 부하 테스트(k6 recruiting-submit)가 쓸 공고 하나와 그 학교 회원 N명을 만든다.
 * <p>
 * 운영진이 만드는 순서와 같은 UseCase를 부른다: 시즌 생성 → 정규 회차 생성 → 지원 양식 저장 → 회차 공개(OPEN).
 * 시즌은 기수·학교마다 하나라 매번 새 학교를 만들어 실행끼리 섞이지 않게 한다.
 * 회원 가입(bcrypt)이 오래 걸리므로 회원을 먼저 만들고, 마감 시각은 회차를 만들기 직전 시각부터 센다.
 * 면접 없는 회차라 면접 가능 시간 Form은 만들지 않는다.
 */
@Service
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class RecruitingSubmitSeedService implements SeedRecruitingSubmitUseCase {

    static final ChallengerTrack TRACK = ChallengerTrack.WEB_PRODUCT_ENGINEER;
    static final String APPLICANT_NAME = "부하지원자";
    private static final String STAFF_NAME = "부하운영진";
    // QA 명단·SEED-002 닉네임 시퀀스(수천 이하)와 겹치지 않도록 멀리 띄운다.
    private static final long NICKNAME_SEQUENCE_OFFSET = 50_000_000L;
    private static final Duration GISU_FALLBACK_BEFORE = Duration.ofDays(30);
    private static final Duration GISU_FALLBACK_AFTER = Duration.ofDays(150);
    private static final Duration DOCUMENT_RESULT_AFTER_DEADLINE = Duration.ofDays(2);
    private static final Duration FINAL_RESULT_AFTER_DEADLINE = Duration.ofDays(4);

    private final Clock clock;
    private final DummyMemberFactory dummyMemberFactory;
    private final GetMemberUseCase getMemberUseCase;
    private final RegisterEmailMemberUseCase registerEmailMemberUseCase;
    private final CreateSeedMemberSystemRoleUseCase createSeedMemberSystemRoleUseCase;
    private final GetGisuUseCase getGisuUseCase;
    private final ManageGisuUseCase manageGisuUseCase;
    private final ManageSchoolUseCase manageSchoolUseCase;
    private final CreateRecruitingSeasonUseCase createSeasonUseCase;
    private final CreateRecruitingRoundUseCase createRoundUseCase;
    private final UpsertRecruitingApplicationFormUseCase upsertApplicationFormUseCase;
    private final UpdateRecruitingRoundStatusUseCase updateRoundStatusUseCase;
    private final GetRecruitingApplicationFormV2UseCase getApplicationFormUseCase;

    @Override
    @Transactional
    public SeedRecruitingSubmitResult seed(SeedRecruitingSubmitCommand command) {
        Long gisuId = currentGisuId(clock.instant());
        long sequence = getMemberUseCase.countAll() + 1;
        String runKey = "rs" + sequence;
        Long schoolId = manageSchoolUseCase.create(CreateSchoolCommand.builder()
            .schoolName("부하테스트대학교 " + runKey)
            .remark("리크루팅 제출 부하 테스트 시드")
            .build());

        List<TermConsents> consents = dummyMemberFactory.snapshotMandatoryConsents();
        Long staffMemberId = register(runKey + "_staff", STAFF_NAME, sequence, schoolId, consents);
        // 시즌 생성 권한(RECRUITING_SEASON_CREATION_FORBIDDEN)을 통과할 운영진. 시스템 역할이라 기수와 무관하다.
        createSeedMemberSystemRoleUseCase.create(
            new CreateSeedMemberSystemRoleCommand(staffMemberId, MemberSystemRoleType.SUPER_ADMIN));
        List<Long> memberIds = new ArrayList<>(command.memberCount());
        for (int i = 1; i <= command.memberCount(); i++) {
            memberIds.add(register(
                "%s_%05d".formatted(runKey, i), APPLICANT_NAME, sequence + i, schoolId, consents));
        }

        Instant now = clock.instant();
        Instant documentStartAt = now.minusSeconds(command.openedSecondsBefore());
        Instant deadline = now.plusSeconds(command.deadlineSeconds());
        Long seasonId = createSeasonUseCase.createSeason(CreateRecruitingSeasonCommand.builder()
            .requesterMemberId(staffMemberId)
            .gisuId(gisuId)
            .schoolId(schoolId)
            .quotas(List.of(RecruitingSeasonTrackQuotaCommand.of(TRACK, command.memberCount())))
            .build());
        Long noticeId = createRoundUseCase.createRound(CreateRecruitingRoundCommand.builder()
            .seasonId(seasonId)
            .type(RecruitingRoundType.REGULAR)
            .title("제출 부하 테스트 " + runKey)
            .configuration(RecruitingRoundConfigurationCommand.of(
                List.of(TRACK),
                false,
                documentStartAt,
                deadline,
                deadline.plus(DOCUMENT_RESULT_AFTER_DEADLINE),
                false,
                null,
                null,
                deadline.plus(FINAL_RESULT_AFTER_DEADLINE),
                null,
                "리크루팅 제출 부하 테스트 공고입니다.",
                null
            ))
            .requesterMemberId(staffMemberId)
            .build());
        upsertApplicationFormUseCase.upsert(UpsertRecruitingApplicationFormCommand.builder()
            .seasonId(seasonId)
            .roundId(noticeId)
            .requesterMemberId(staffMemberId)
            .sections(formSections())
            .build());
        updateRoundStatusUseCase.updateRoundStatus(UpdateRecruitingRoundStatusCommand.builder()
            .seasonId(seasonId)
            .roundId(noticeId)
            .status(RecruitingRoundStatus.OPEN)
            .requesterMemberId(staffMemberId)
            .build());

        // 지원자 화면과 같은 조회로 ID를 읽어, k6가 실제 지원자가 받는 양식대로 답하게 한다.
        RecruitingApplicationFormV2Info form = getApplicationFormUseCase.getApplicationForm(memberIds.get(0), noticeId);
        return new SeedRecruitingSubmitResult(
            gisuId, schoolId, seasonId, noticeId, staffMemberId, List.copyOf(memberIds),
            documentStartAt, deadline, TRACK, questionsOf(form));
    }

    /**
     * 공고 기수 = 오늘을 포함하는 기수(지원자 탭이 보는 기수). 없을 때만 다음 기수를 만든다.
     */
    private Long currentGisuId(Instant now) {
        return getGisuUseCase.findGisuByDate(now)
            .map(GisuInfo::gisuId)
            .orElseGet(() -> manageGisuUseCase.create(CreateGisuCommand.builder()
                .generation(nextGeneration())
                .startAt(now.minus(GISU_FALLBACK_BEFORE))
                .endAt(now.plus(GISU_FALLBACK_AFTER))
                .build()));
    }

    private long nextGeneration() {
        return getGisuUseCase.getList().stream()
            .map(GisuInfo::generation)
            .max(Comparator.naturalOrder())
            .orElse(0L) + 1;
    }

    private Long register(String emailLocalPart, String name, long sequence, Long schoolId, List<TermConsents> consents) {
        return registerEmailMemberUseCase.register(dummyMemberFactory.emailCommand(
            emailLocalPart, name, NICKNAME_SEQUENCE_OFFSET + sequence, schoolId, consents));
    }

    /**
     * 공통 섹션: 필수 단답, 필수 단일 선택, 선택 체크박스. 지원 파트 섹션: 필수 장문.
     */
    private static List<SectionEntry> formSections() {
        SectionEntry common = SectionEntry.builder()
            .clientKey("common")
            .title("기본 정보")
            .type(RecruitingFormSectionType.COMMON)
            .questions(List.of(
                question(QuestionType.SHORT_TEXT, "한 줄 자기소개", true, List.of()),
                question(QuestionType.RADIO, "활동 가능한 요일", true, List.of("평일 저녁", "주말", "둘 다")),
                question(QuestionType.CHECKBOX, "관심 있는 분야", false, List.of("프론트엔드", "백엔드", "인프라"))
            ))
            .build();
        SectionEntry track = SectionEntry.builder()
            .clientKey("track-web")
            .title("웹 파트")
            .type(RecruitingFormSectionType.TRACK)
            .track(TRACK)
            .questions(List.of(question(QuestionType.LONG_TEXT, "웹 개발 경험", true, List.of())))
            .build();
        return List.of(common, track);
    }

    private static QuestionEntry question(QuestionType type, String title, boolean required, List<String> options) {
        return QuestionEntry.builder()
            .type(type)
            .title(title)
            .required(required)
            .options(options.stream().map(content -> OptionEntry.builder().content(content).build()).toList())
            .build();
    }

    private static Questions questionsOf(RecruitingApplicationFormV2Info form) {
        List<Question> common = sectionQuestions(form, RecruitingFormSectionType.COMMON);
        Question singleChoice = questionOf(common, QuestionType.RADIO);
        Question checkbox = questionOf(common, QuestionType.CHECKBOX);
        return new Questions(
            questionOf(common, QuestionType.SHORT_TEXT).questionId(),
            singleChoice.questionId(),
            singleChoice.options().stream().map(Option::optionId).toList(),
            checkbox.questionId(),
            checkbox.options().stream().map(Option::optionId).toList(),
            questionOf(sectionQuestions(form, RecruitingFormSectionType.TRACK), QuestionType.LONG_TEXT).questionId()
        );
    }

    private static List<Question> sectionQuestions(RecruitingApplicationFormV2Info form, RecruitingFormSectionType type) {
        return form.sections().stream()
            .filter(section -> section.type() == type)
            .map(RecruitingApplicationFormSectionInfo::questions)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("시드 지원 양식에 " + type + " 섹션이 없습니다"));
    }

    private static Question questionOf(List<Question> questions, QuestionType type) {
        return questions.stream()
            .filter(question -> question.type() == type)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("시드 지원 양식에 " + type + " 문항이 없습니다"));
    }
}
