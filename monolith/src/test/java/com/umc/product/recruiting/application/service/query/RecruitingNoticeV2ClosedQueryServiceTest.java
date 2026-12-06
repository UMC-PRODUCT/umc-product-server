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
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.member.application.port.in.query.dto.MemberInfo;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.GetSchoolUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingClosedNoticesV2Info;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationFormPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingRoundPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonPort;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingRoundConfiguration;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.recruiting.domain.enums.RecruitingRoundStatus;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecruitingNoticeV2QueryService 마감 공고 목록 조회")
class RecruitingNoticeV2ClosedQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T03:00:00Z");
    private static final Long MEMBER_ID = 1L;
    private static final Long SCHOOL_ID = 10L;
    private static final Long GISU_ID = 11L;
    private static final ChallengerTrack TRACK = ChallengerTrack.PLAN;
    private static final Instant CLOSED_WINDOW = NOW.minus(Duration.ofDays(30));
    private static final Instant OPEN_WINDOW = NOW.minus(Duration.ofDays(1));
    private static final Instant UPCOMING_WINDOW = NOW.plus(Duration.ofDays(1));

    @Mock
    GetMemberUseCase getMemberUseCase;
    @Mock
    GetGisuUseCase getGisuUseCase;
    @Mock
    GetSchoolUseCase getSchoolUseCase;
    @Mock
    LoadRecruitingSeasonPort loadSeasonPort;
    @Mock
    LoadRecruitingRoundPort loadRoundPort;
    @Mock
    LoadRecruitingApplicationFormPort loadApplicationFormPort;
    @Mock
    Clock clock;

    @InjectMocks
    RecruitingNoticeV2QueryService service;

    private final Map<Long, RecruitingApplicationForm> forms = new HashMap<>();
    private RecruitingSeason season;

    @BeforeEach
    void setUp() {
        season = RecruitingSeason.create(GISU_ID, SCHOOL_ID);
        ReflectionTestUtils.setField(season, "id", 100L);
    }

    @Test
    @DisplayName("마감 목록은 정규 → 추가 1차 → 추가 2차 순이고, 진행 중·접수 전 공고는 빠진다")
    void listsClosedNoticesInDisplayOrder() {
        // given
        givenMemberWithSchool();
        givenCurrentGisu();
        RecruitingRound additional2 = published(additional(2, 201L));
        RecruitingRound regular = published(regular(202L));
        RecruitingRound additional1 = published(additional(1, 203L));
        RecruitingRound open = published(regularLike(OPEN_WINDOW, 204L, 3));
        RecruitingRound upcoming = published(regularLike(UPCOMING_WINDOW, 205L, 4));
        givenRounds(additional2, regular, additional1, open, upcoming);
        given(getSchoolUseCase.getSchoolDetail(SCHOOL_ID)).willReturn(school());

        // when
        RecruitingClosedNoticesV2Info result = service.getClosedNotices(MEMBER_ID);

        // then
        assertThat(result.generation()).isEqualTo(11L);
        assertThat(result.notices()).extracting("noticeId").containsExactly(202L, 203L, 201L);
    }

    @Test
    @DisplayName("마감 카드의 모집 파트는 PM → Design → Web PE → Mobile PE 순으로 돌려준다")
    void sortsRecruitableTracksOfClosedCard() {
        // given
        givenMemberWithSchool();
        givenCurrentGisu();
        RecruitingRound round = published(regular(202L));
        ReflectionTestUtils.setField(round, "recruitableTracks", new ArrayList<>(List.of(
            ChallengerTrack.MOBILE_PRODUCT_ENGINEER,
            ChallengerTrack.PLAN,
            ChallengerTrack.WEB_PRODUCT_ENGINEER,
            ChallengerTrack.DESIGN
        )));
        givenRounds(round);
        given(getSchoolUseCase.getSchoolDetail(SCHOOL_ID)).willReturn(school());

        // when
        RecruitingClosedNoticesV2Info result = service.getClosedNotices(MEMBER_ID);

        // then
        assertThat(result.notices().get(0).recruitableTracks()).containsExactly(
            ChallengerTrack.PLAN,
            ChallengerTrack.DESIGN,
            ChallengerTrack.WEB_PRODUCT_ENGINEER,
            ChallengerTrack.MOBILE_PRODUCT_ENGINEER
        );
    }

    @Test
    @DisplayName("운영진이 닫아 회차와 지원 양식이 모두 CLOSED면 접수 기간 안이어도 마감 목록에 나온다")
    void roundClosedByOperatorIsListed() {
        // given
        givenMemberWithSchool();
        givenCurrentGisu();
        givenRounds(closedByOperator(regularLike(OPEN_WINDOW, 200L, 1)));
        given(getSchoolUseCase.getSchoolDetail(SCHOOL_ID)).willReturn(school());

        // when
        RecruitingClosedNoticesV2Info result = service.getClosedNotices(MEMBER_ID);

        // then
        assertThat(result.notices()).extracting("noticeId").containsExactly(200L);
    }

    @Test
    @DisplayName("초안 회차와 초안·없는 지원 양식 공고는 마감 기간이 지나도 목록에서 빠진다")
    void excludesDraftNotices() {
        // given
        givenMemberWithSchool();
        givenCurrentGisu();
        RecruitingRound draftRound = regularLike(CLOSED_WINDOW, 201L, 1);
        RecruitingRound draftForm = openedRound(regularLike(CLOSED_WINDOW, 202L, 2));
        RecruitingRound withoutForm = openedRound(regularLike(CLOSED_WINDOW, 203L, 3));
        RecruitingApplicationForm draftRoundForm = RecruitingApplicationForm.create(draftRound, 901L);
        RecruitingApplicationForm unpublished = RecruitingApplicationForm.create(draftForm, 902L);
        given(loadSeasonPort.findByGisuIdAndSchoolId(GISU_ID, SCHOOL_ID)).willReturn(Optional.of(season));
        given(loadRoundPort.listBySeasonId(100L)).willReturn(List.of(draftRound, draftForm, withoutForm));
        given(loadApplicationFormPort.listByRoundIds(List.of(201L, 202L, 203L)))
            .willReturn(List.of(draftRoundForm, unpublished));

        // when
        RecruitingClosedNoticesV2Info result = service.getClosedNotices(MEMBER_ID);

        // then
        assertThat(result.generation()).isEqualTo(11L);
        assertThat(result.notices()).isEmpty();
        then(getSchoolUseCase).should(never()).getSchoolDetail(any());
    }

    @Test
    @DisplayName("내 학교가 이번 기수에 모집을 열지 않았으면 기수와 빈 목록을 돌려준다")
    void returnsEmptyListWhenNoSeason() {
        // given
        givenMemberWithSchool();
        givenCurrentGisu();
        given(loadSeasonPort.findByGisuIdAndSchoolId(GISU_ID, SCHOOL_ID)).willReturn(Optional.empty());

        // when
        RecruitingClosedNoticesV2Info result = service.getClosedNotices(MEMBER_ID);

        // then
        assertThat(result.generation()).isEqualTo(11L);
        assertThat(result.notices()).isEmpty();
    }

    @Test
    @DisplayName("기수 사이 공백기에는 기수를 null로, 목록을 빈 배열로 돌려준다")
    void returnsEmptyDuringGisuGap() {
        // given
        givenMemberWithSchool();
        given(clock.instant()).willReturn(NOW);
        given(getGisuUseCase.findGisuByDate(NOW)).willReturn(Optional.empty());

        // when
        RecruitingClosedNoticesV2Info result = service.getClosedNotices(MEMBER_ID);

        // then
        assertThat(result.generation()).isNull();
        assertThat(result.notices()).isEmpty();
        then(loadSeasonPort).should(never()).findByGisuIdAndSchoolId(any(), any());
    }

    private void givenMemberWithSchool() {
        given(getMemberUseCase.getById(MEMBER_ID))
            .willReturn(MemberInfo.builder().id(MEMBER_ID).schoolId(SCHOOL_ID).build());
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

    private void givenRounds(RecruitingRound... rounds) {
        given(loadSeasonPort.findByGisuIdAndSchoolId(GISU_ID, SCHOOL_ID)).willReturn(Optional.of(season));
        given(loadRoundPort.listBySeasonId(100L)).willReturn(List.of(rounds));
        List<Long> roundIds = Arrays.stream(rounds).map(RecruitingRound::getId).toList();
        given(loadApplicationFormPort.listByRoundIds(roundIds)).willReturn(
            Arrays.stream(rounds).map(this::formOf).toList()
        );
    }

    private RecruitingApplicationForm formOf(RecruitingRound round) {
        return forms.get(round.getId());
    }

    /** 회차를 공개(OPEN)하고 게시된 지원 양식을 함께 만든다. 접수 기간은 회차 설정이 정한다. */
    private RecruitingRound published(RecruitingRound round) {
        openedRound(round);
        RecruitingApplicationForm form = RecruitingApplicationForm.create(round, 900L + round.getId());
        form.publish(List.of(TRACK));
        forms.put(round.getId(), form);
        return round;
    }

    /** 운영진이 회차를 닫으면 지원 양식도 함께 닫힌다(RecruitingRoundCommandService의 CLOSED 처리와 같음). */
    private RecruitingRound closedByOperator(RecruitingRound round) {
        published(round);
        round.close();
        forms.get(round.getId()).close();
        return round;
    }

    private RecruitingRound openedRound(RecruitingRound round) {
        if (round.getStatus() == RecruitingRoundStatus.DRAFT) {
            round.open();
        }
        return round;
    }

    private RecruitingRound regular(Long id) {
        return regularLike(CLOSED_WINDOW, id, 1);
    }

    private RecruitingRound additional(int roundNo, Long id) {
        RecruitingRound round = RecruitingRound.createAdditional(season, roundNo, configuration(CLOSED_WINDOW));
        ReflectionTestUtils.setField(round, "id", id);
        return round;
    }

    /** 정규 모집 형태의 회차. 서로 다른 회차를 만들기 위해 제목에 번호를 붙인다. */
    private RecruitingRound regularLike(Instant documentStartAt, Long id, int seq) {
        RecruitingRound round = RecruitingRound.createRegular(season, "공고 " + seq, configuration(documentStartAt));
        ReflectionTestUtils.setField(round, "id", id);
        return round;
    }

    private RecruitingRoundConfiguration configuration(Instant documentStartAt) {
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

    private SchoolDetailInfo school() {
        return new SchoolDetailInfo(
            1L,
            "지부",
            "UMC대학교",
            "UMC",
            SCHOOL_ID,
            null,
            "https://cdn.test/logo.png",
            List.of(),
            true,
            null,
            null
        );
    }
}
