package com.umc.product.recruiting.application.service.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.LongStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.GetSchoolUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingNoticeCardV2Info;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingPublicNoticesV2Info;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationFormPort;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingNoticeStatus;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingRoundConfiguration;
import com.umc.product.recruiting.domain.RecruitingSeason;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
@DisplayName("RecruitingPublicNoticeV2QueryService 비로그인 공고 목록")
class RecruitingPublicNoticeV2QueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T03:00:00Z");
    private static final Long GISU_ID = 11L;
    private static final ChallengerTrack TRACK = ChallengerTrack.PLAN;

    @Mock
    GetGisuUseCase getGisuUseCase;
    @Mock
    GetSchoolUseCase getSchoolUseCase;
    @Mock
    LoadRecruitingApplicationFormPort loadApplicationFormPort;
    @Mock
    Clock clock;

    RecruitingPublicNoticeV2QueryService service;

    @BeforeEach
    void setUp() {
        service = new RecruitingPublicNoticeV2QueryService(
            getGisuUseCase,
            new RecruitingNoticeV2Finder(getGisuUseCase, loadApplicationFormPort),
            new RecruitingApplicationSchoolReader(getSchoolUseCase),
            clock
        );
    }

    @Test
    @DisplayName("진행 중은 학교마다 로그인 탭이 고르는 1건만 서류 마감이 가까운 순으로 담고, 마감·초안·시작 전 공고는 빼며, 여러 건이어도 경고 로그를 남기지 않는다")
    void listsOneOpenNoticePerSchoolClosingSoonestFirst(CapturedOutput output) {
        // given
        givenCurrentGisu();
        RecruitingSeason a = season(100L, 10L);
        RecruitingSeason b = season(101L, 20L);
        RecruitingApplicationForm aFirst = published(a, 1L, NOW.minus(Duration.ofDays(1)), NOW.minus(Duration.ofDays(9)));
        RecruitingApplicationForm aLater = published(a, 2L, NOW.minus(Duration.ofDays(3)), NOW.minus(Duration.ofDays(8)));
        RecruitingApplicationForm bOpen = published(b, 3L, NOW.minus(Duration.ofDays(2)), NOW.minus(Duration.ofDays(9)));
        RecruitingApplicationForm bClosed = published(b, 4L, NOW.minus(Duration.ofDays(20)), NOW.minus(Duration.ofDays(30)));
        RecruitingApplicationForm bDraft = draft(b, 5L, NOW.minus(Duration.ofDays(1)));
        RecruitingApplicationForm bUpcoming = published(b, 6L, NOW.plus(Duration.ofDays(1)), NOW.minus(Duration.ofDays(9)));
        givenNotices(aFirst, aLater, bOpen, bClosed, bDraft, bUpcoming);
        givenSchools(school(10L, "가대학교"), school(20L, "나대학교"));

        // when
        RecruitingPublicNoticesV2Info result = service.listPublicNotices(RecruitingNoticeStatus.OPEN, 1);

        // then
        assertThat(result.generation()).isEqualTo(11L);
        assertThat(result.notices()).extracting(RecruitingNoticeCardV2Info::noticeId).containsExactly(3L, 1L);
        assertThat(result.notices()).extracting(RecruitingNoticeCardV2Info::schoolName)
            .containsExactly("나대학교", "가대학교");
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.totalPages()).isEqualTo(1);
        assertThat(output).doesNotContain("진행 중인 리크루팅 공고가 여러 건");
    }

    @Test
    @DisplayName("마감은 초안·진행 중을 빼고 서류 마감이 최근인 순으로 담는다")
    void listsClosedNoticesMostRecentlyClosedFirst() {
        // given
        givenCurrentGisu();
        RecruitingSeason a = season(100L, 10L);
        RecruitingSeason b = season(101L, 20L);
        RecruitingApplicationForm older = published(a, 1L, NOW.minus(Duration.ofDays(30)), NOW.minus(Duration.ofDays(40)));
        RecruitingApplicationForm recent = published(b, 2L, NOW.minus(Duration.ofDays(10)), NOW.minus(Duration.ofDays(40)));
        RecruitingApplicationForm open = published(b, 3L, NOW.minus(Duration.ofDays(1)), NOW.minus(Duration.ofDays(5)));
        RecruitingApplicationForm draft = draft(a, 4L, NOW.minus(Duration.ofDays(20)));
        givenNotices(older, recent, open, draft);
        givenSchools(school(10L, "가대학교"), school(20L, "나대학교"));

        // when
        RecruitingPublicNoticesV2Info result = service.listPublicNotices(RecruitingNoticeStatus.CLOSED, 1);

        // then
        assertThat(result.notices()).extracting(RecruitingNoticeCardV2Info::noticeId).containsExactly(2L, 1L);
    }

    @ParameterizedTest(name = "요청 {0}쪽 → {1}쪽, 공고 {2}개")
    @CsvSource({"1, 1, 6", "2, 2, 2", "5, 2, 2", "0, 1, 6", "-3, 1, 6"})
    @DisplayName("6개씩 자르고, 범위를 넘는 페이지는 가장 가까운 페이지를 돌려주며, 학교는 그 페이지 학교만 한 번에 읽는다")
    void pagesBySixAndClampsOutOfRangePage(int requestedPage, int expectedPage, int expectedCount) {
        // given
        givenCurrentGisu();
        List<RecruitingApplicationForm> notices = new ArrayList<>();
        List<SchoolDetailInfo> schools = new ArrayList<>();
        LongStream.rangeClosed(1, 8).forEach(i -> {
            RecruitingSeason season = season(100L + i, 10L * i);
            notices.add(published(season, i, NOW.minus(Duration.ofHours(i)), NOW.minus(Duration.ofDays(9))));
            schools.add(school(10L * i, "학교" + i));
        });
        givenNotices(notices.toArray(RecruitingApplicationForm[]::new));
        given(getSchoolUseCase.listDetailsByIds(any())).willAnswer(invocation -> {
            Set<Long> ids = invocation.getArgument(0);
            return schools.stream().filter(school -> ids.contains(school.schoolId())).toList();
        });

        // when
        RecruitingPublicNoticesV2Info result = service.listPublicNotices(RecruitingNoticeStatus.OPEN, requestedPage);

        // then
        assertThat(result.page()).isEqualTo(expectedPage);
        assertThat(result.totalPages()).isEqualTo(2);
        assertThat(result.notices()).hasSize(expectedCount);
        assertThat(result.notices()).allSatisfy(card -> assertThat(card.schoolName()).isNotNull());
        then(getSchoolUseCase).should().listDetailsByIds(any());
    }

    @Test
    @DisplayName("공고가 없으면 1쪽·전체 0쪽·빈 목록이고 학교를 읽지 않는다")
    void returnsEmptyPageWithoutReadingSchools() {
        // given
        givenCurrentGisu();
        givenNotices();

        // when
        RecruitingPublicNoticesV2Info result = service.listPublicNotices(RecruitingNoticeStatus.OPEN, 3);

        // then
        assertThat(result.notices()).isEmpty();
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.totalPages()).isZero();
        then(getSchoolUseCase).should(never()).listDetailsByIds(any());
    }

    @Test
    @DisplayName("기수 사이 공백기면 generation 없이 빈 목록이고 공고를 읽지 않는다")
    void returnsEmptyBetweenGisus() {
        // given
        given(clock.instant()).willReturn(NOW);
        given(getGisuUseCase.findGisuByDate(NOW)).willReturn(Optional.empty());

        // when
        RecruitingPublicNoticesV2Info result = service.listPublicNotices(RecruitingNoticeStatus.CLOSED, 1);

        // then
        assertThat(result.generation()).isNull();
        assertThat(result.notices()).isEmpty();
        then(loadApplicationFormPort).should(never()).listActiveByGisuId(any());
    }

    private void givenCurrentGisu() {
        given(clock.instant()).willReturn(NOW);
        given(getGisuUseCase.findGisuByDate(NOW)).willReturn(Optional.of(new GisuInfo(
            GISU_ID,
            11L,
            Instant.parse("2026-09-01T00:00:00Z"),
            Instant.parse("2027-02-28T23:59:59Z"),
            true
        )));
    }

    private void givenNotices(RecruitingApplicationForm... notices) {
        given(loadApplicationFormPort.listActiveByGisuId(GISU_ID)).willReturn(List.of(notices));
    }

    private void givenSchools(SchoolDetailInfo... schools) {
        given(getSchoolUseCase.listDetailsByIds(any())).willReturn(List.of(schools));
    }

    private static RecruitingSeason season(Long id, Long schoolId) {
        RecruitingSeason season = RecruitingSeason.create(GISU_ID, schoolId);
        ReflectionTestUtils.setField(season, "id", id);
        return season;
    }

    private static RecruitingApplicationForm published(
        RecruitingSeason season,
        Long roundId,
        Instant documentStartAt,
        Instant createdAt
    ) {
        RecruitingRound round = round(season, roundId, documentStartAt, createdAt);
        round.open();
        RecruitingApplicationForm form = RecruitingApplicationForm.create(round, 900L + roundId);
        form.publish(List.of(TRACK));
        return form;
    }

    private static RecruitingApplicationForm draft(RecruitingSeason season, Long roundId, Instant documentStartAt) {
        return RecruitingApplicationForm.create(round(season, roundId, documentStartAt, documentStartAt), 900L + roundId);
    }

    private static RecruitingRound round(
        RecruitingSeason season,
        Long id,
        Instant documentStartAt,
        Instant createdAt
    ) {
        Instant documentEndAt = documentStartAt.plus(Duration.ofDays(7));
        RecruitingRound round = RecruitingRound.createRegular(season, RecruitingRoundConfiguration.of(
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
        ));
        ReflectionTestUtils.setField(round, "id", id);
        ReflectionTestUtils.setField(round, "createdAt", createdAt);
        return round;
    }

    private static SchoolDetailInfo school(Long schoolId, String name) {
        return new SchoolDetailInfo(1L, "지부", name, "UMC", schoolId, null, null, List.of(), true, null, null);
    }
}
