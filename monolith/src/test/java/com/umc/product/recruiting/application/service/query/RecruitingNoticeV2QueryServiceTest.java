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
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingOpenNoticeV2Info;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationFormPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingRoundPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonPort;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingRoundConfiguration;
import com.umc.product.recruiting.domain.RecruitingSeason;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecruitingNoticeV2QueryService 진행 중인 공고 조회")
class RecruitingNoticeV2QueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T03:00:00Z");
    private static final Long MEMBER_ID = 1L;
    private static final Long SCHOOL_ID = 10L;
    private static final Long GISU_ID = 11L;
    private static final ChallengerTrack TRACK = ChallengerTrack.PLAN;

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

    RecruitingNoticeV2QueryService service;

    private RecruitingSeason season;

    @BeforeEach
    void setUp() {
        RecruitingNoticeV2Finder noticeFinder = new RecruitingNoticeV2Finder(
            getGisuUseCase,
            loadRoundPort,
            loadApplicationFormPort
        );
        service = new RecruitingNoticeV2QueryService(
            getMemberUseCase,
            getGisuUseCase,
            getSchoolUseCase,
            loadSeasonPort,
            noticeFinder,
            clock
        );
        season = RecruitingSeason.create(GISU_ID, SCHOOL_ID);
        ReflectionTestUtils.setField(season, "id", 100L);
    }

    @Test
    @DisplayName("모집 파트는 운영진이 넣은 순서와 무관하게 PM → Design → Web PE → Mobile PE 순으로 돌려준다")
    void sortsRecruitableTracksInChipOrder() {
        // given
        givenMemberWithSchool();
        givenCurrentGisu();
        RecruitingRound round = round(200L, NOW.minus(Duration.ofDays(1)), Instant.parse("2026-11-20T00:00:00Z"));
        givenRoundsWithPublishedForms(round);
        ReflectionTestUtils.setField(round, "recruitableTracks", new ArrayList<>(List.of(
            ChallengerTrack.MOBILE_PRODUCT_ENGINEER,
            ChallengerTrack.PLAN,
            ChallengerTrack.WEB_PRODUCT_ENGINEER,
            ChallengerTrack.DESIGN
        )));
        given(getSchoolUseCase.getSchoolDetail(SCHOOL_ID)).willReturn(school());

        // when
        RecruitingOpenNoticeV2Info result = service.getOpenNotice(MEMBER_ID);

        // then
        assertThat(result.notice().recruitableTracks()).containsExactly(
            ChallengerTrack.PLAN,
            ChallengerTrack.DESIGN,
            ChallengerTrack.WEB_PRODUCT_ENGINEER,
            ChallengerTrack.MOBILE_PRODUCT_ENGINEER
        );
    }

    @Test
    @DisplayName("서류 접수 시작 전 공고는 진행 중으로 보이지 않는다")
    void hidesNoticeBeforeDocumentStart() {
        // given
        givenMemberWithSchool();
        givenCurrentGisu();
        RecruitingRound upcoming = round(200L, NOW.plus(Duration.ofDays(1)), Instant.parse("2026-11-20T00:00:00Z"));
        givenRoundsWithPublishedForms(upcoming);

        // when
        RecruitingOpenNoticeV2Info result = service.getOpenNotice(MEMBER_ID);

        // then
        assertThat(result.generation()).isEqualTo(11L);
        assertThat(result.notice()).isNull();
        then(getSchoolUseCase).should(never()).getSchoolDetail(any());
    }

    @Test
    @DisplayName("지원서 양식이 공개되지 않은 공고는 진행 중으로 보이지 않는다")
    void hidesNoticeWithUnpublishedForm() {
        // given
        givenMemberWithSchool();
        givenCurrentGisu();
        RecruitingRound round = round(200L, NOW.minus(Duration.ofDays(1)), Instant.parse("2026-11-20T00:00:00Z"));
        given(loadSeasonPort.findByGisuIdAndSchoolId(GISU_ID, SCHOOL_ID)).willReturn(Optional.of(season));
        given(loadRoundPort.listBySeasonId(100L)).willReturn(List.of(round));
        given(loadApplicationFormPort.listByRoundIds(List.of(200L)))
            .willReturn(List.of(RecruitingApplicationForm.create(round, 900L)));

        // when
        RecruitingOpenNoticeV2Info result = service.getOpenNotice(MEMBER_ID);

        // then
        assertThat(result.notice()).isNull();
    }

    @Test
    @DisplayName("진행 중인 공고가 여러 건이면 먼저 만든 공고를, 만든 시각이 같으면 ID가 작은 공고를 돌려준다")
    void returnsEarliestCreatedWhenSeveralOpen() {
        // given
        givenMemberWithSchool();
        givenCurrentGisu();
        RecruitingRound later = round(200L, NOW.minus(Duration.ofDays(1)), Instant.parse("2026-11-21T00:00:00Z"));
        RecruitingRound earlier = round(300L, NOW.minus(Duration.ofDays(1)), Instant.parse("2026-11-20T00:00:00Z"));
        RecruitingRound sameTimeSmallerId = round(
            250L,
            NOW.minus(Duration.ofDays(1)),
            Instant.parse("2026-11-20T00:00:00Z")
        );
        givenRoundsWithPublishedForms(later, earlier, sameTimeSmallerId);
        given(getSchoolUseCase.getSchoolDetail(SCHOOL_ID)).willReturn(school());

        // when
        RecruitingOpenNoticeV2Info result = service.getOpenNotice(MEMBER_ID);

        // then
        assertThat(result.notice().noticeId()).isEqualTo(250L);
    }

    @Test
    @DisplayName("내 학교가 이번 기수에 모집을 열지 않았으면 기수만 돌려준다")
    void returnsGenerationOnlyWhenNoSeason() {
        // given
        givenMemberWithSchool();
        givenCurrentGisu();
        given(loadSeasonPort.findByGisuIdAndSchoolId(GISU_ID, SCHOOL_ID)).willReturn(Optional.empty());

        // when
        RecruitingOpenNoticeV2Info result = service.getOpenNotice(MEMBER_ID);

        // then
        assertThat(result.generation()).isEqualTo(11L);
        assertThat(result.notice()).isNull();
    }

    @Test
    @DisplayName("기수 사이 공백기에는 오류 없이 기수와 공고를 모두 비운다")
    void returnsEmptyDuringGisuGap() {
        // given
        givenMemberWithSchool();
        given(clock.instant()).willReturn(NOW);
        given(getGisuUseCase.findGisuByDate(NOW)).willReturn(Optional.empty());

        // when
        RecruitingOpenNoticeV2Info result = service.getOpenNotice(MEMBER_ID);

        // then
        assertThat(result.generation()).isNull();
        assertThat(result.notice()).isNull();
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

    private void givenRoundsWithPublishedForms(RecruitingRound... rounds) {
        given(loadSeasonPort.findByGisuIdAndSchoolId(GISU_ID, SCHOOL_ID)).willReturn(Optional.of(season));
        given(loadRoundPort.listBySeasonId(100L)).willReturn(List.of(rounds));
        List<Long> roundIds = Arrays.stream(rounds).map(RecruitingRound::getId).toList();
        List<RecruitingApplicationForm> forms = Arrays.stream(rounds)
            .map(round -> {
                RecruitingApplicationForm form = RecruitingApplicationForm.create(round, 900L + round.getId());
                form.publish(List.of(TRACK));
                return form;
            })
            .toList();
        given(loadApplicationFormPort.listByRoundIds(roundIds)).willReturn(forms);
    }

    private RecruitingRound round(Long id, Instant documentStartAt, Instant createdAt) {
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
        round.open();
        ReflectionTestUtils.setField(round, "id", id);
        ReflectionTestUtils.setField(round, "createdAt", createdAt);
        return round;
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
