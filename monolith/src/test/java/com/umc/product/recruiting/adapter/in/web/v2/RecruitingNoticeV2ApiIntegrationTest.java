package com.umc.product.recruiting.adapter.in.web.v2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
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

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.global.config.QueryStatsHolder;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.application.port.out.SaveMemberPort;
import com.umc.product.member.domain.Member;
import com.umc.product.organization.application.port.out.command.SaveGisuPort;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.organization.domain.Gisu;
import com.umc.product.organization.domain.School;
import com.umc.product.recruiting.application.port.in.query.ListPublicRecruitingNoticesV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingPublicNoticesV2Info;
import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationFormPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingRoundPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingSeasonPort;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingNoticeStatus;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingRoundConfiguration;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.SchoolFixture;

@DisplayName("리크루팅 V2 지원자 모집 공고 조회")
class RecruitingNoticeV2ApiIntegrationTest extends IntegrationTestSupport {

    private static final String PATH = "/api/v2/recruiting/notices/open";
    private static final String CLOSED_PATH = "/api/v2/recruiting/notices/closed";
    private static final String NOTICE_PATH = "/api/v2/recruiting/notices/{noticeId}";
    private static final String PUBLIC_PATH = "/api/v2/recruiting/notices/public";
    private static final String TOKEN = "recruiting-notice-token";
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
    private RefreshMaintenanceStateUseCase refreshMaintenanceStateUseCase;
    @Autowired
    private ListPublicRecruitingNoticesV2UseCase listPublicNoticesUseCase;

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
    @DisplayName("내 학교의 서류 접수 중인 공고를 본문과 일정과 함께 응답한다")
    void returnsOpenNoticeOfMySchool() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), school.getId()));
        RecruitingRound round = savePublishedRound(RecruitingRound.createRegular(
            season,
            "11기 본모집",
            configuration(now.minus(Duration.ofDays(1)))
        ));

        // when & then
        getAsMember(memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.generation").value(gisu.getGeneration()))
            .andExpect(jsonPath("$.result.notice.noticeId").value(round.getId()))
            .andExpect(jsonPath("$.result.notice.title").value("11기 본모집"))
            .andExpect(jsonPath("$.result.notice.schoolName").value("UMC대학교"))
            .andExpect(jsonPath("$.result.notice.recruitableTracks[0]").value(TRACK.name()))
            .andExpect(jsonPath("$.result.notice.announcement").value("공고 본문"))
            .andExpect(jsonPath("$.result.notice.documentStartAt")
                .value(now.minus(Duration.ofDays(1)).toString()))
            .andExpect(jsonPath("$.result.notice.documentEndAt")
                .value(now.plus(Duration.ofDays(6)).toString()))
            .andExpect(jsonPath("$.result.notice.documentResultPublishedAt")
                .value(now.plus(Duration.ofDays(8)).toString()))
            .andExpect(jsonPath("$.result.notice.interviewStartAt").value(nullValue()))
            .andExpect(jsonPath("$.result.notice.interviewEndAt").value(nullValue()))
            .andExpect(jsonPath("$.result.notice.finalResultPublishedAt")
                .value(now.plus(Duration.ofDays(15)).toString()))
            .andExpect(jsonPath("$.result.notice.createdAt").isNotEmpty());
    }

    @Test
    @DisplayName("다른 학교의 진행 중인 공고는 보이지 않는다")
    void hidesOpenNoticeOfOtherSchool() throws Exception {
        // given
        School otherSchool = schoolFixture.학교("다른대학교");
        Long memberId = memberOf(school.getId());
        RecruitingSeason otherSeason = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), otherSchool.getId()));
        savePublishedRound(RecruitingRound.createRegular(otherSeason, configuration(now.minus(Duration.ofDays(1)))));

        // when & then
        getAsMember(memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.notice").value(nullValue()));
    }

    @Test
    @DisplayName("학교가 없는 회원은 400 MEMBER-0009를 응답한다")
    void memberWithoutSchoolIsRejected() throws Exception {
        // given
        Long memberId = memberOf(null);

        // when & then
        getAsMember(memberId)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("MEMBER-0009"));
    }

    @Test
    @DisplayName("로그인하지 않으면 세 API 모두 401을 응답한다")
    void anonymousRequestIsUnauthorized() throws Exception {
        // when & then
        mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(CLOSED_PATH)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(NOTICE_PATH, 1L)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("마감 목록은 운영진이 닫은 내 학교 공고를 카드 필드와 함께 응답한다")
    void returnsClosedNoticesOfMySchool() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), school.getId()));
        RecruitingRound closed = saveClosedRound(RecruitingRound.createRegular(
            season, "11기 본모집", configuration(now.minus(Duration.ofDays(30)))
        ));

        // when & then
        getAs(CLOSED_PATH, memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.generation").value(gisu.getGeneration()))
            .andExpect(jsonPath("$.result.notices.length()").value(1))
            .andExpect(jsonPath("$.result.notices[0].noticeId").value(closed.getId()))
            .andExpect(jsonPath("$.result.notices[0].title").value("11기 본모집"))
            .andExpect(jsonPath("$.result.notices[0].schoolName").value("UMC대학교"))
            .andExpect(jsonPath("$.result.notices[0].recruitableTracks[0]").value(TRACK.name()))
            .andExpect(jsonPath("$.result.notices[0].documentStartAt")
                .value(now.minus(Duration.ofDays(30)).toString()))
            .andExpect(jsonPath("$.result.notices[0].documentEndAt")
                .value(now.minus(Duration.ofDays(23)).toString()));
    }

    @Test
    @DisplayName("마감된 공고가 없으면 notices를 빈 배열로 응답한다")
    void returnsEmptyClosedNotices() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), school.getId()));
        savePublishedRound(RecruitingRound.createRegular(season, configuration(now.minus(Duration.ofDays(1)))));

        // when & then
        getAs(CLOSED_PATH, memberId)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.generation").value(gisu.getGeneration()))
            .andExpect(jsonPath("$.result.notices.length()").value(0));
    }

    @Test
    @DisplayName("공고 본문은 운영진이 닫은 내 학교 공고를 응답한다")
    void returnsNoticeDetailOfClosedNotice() throws Exception {
        // given
        Long memberId = memberOf(school.getId());
        RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), school.getId()));
        RecruitingRound closed = saveClosedRound(RecruitingRound.createRegular(
            season, "11기 본모집", configuration(now.minus(Duration.ofDays(30)))
        ));

        // when & then
        getNotice(memberId, closed.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.noticeId").value(closed.getId()))
            .andExpect(jsonPath("$.result.title").value("11기 본모집"))
            .andExpect(jsonPath("$.result.announcement").value("공고 본문"));
    }

    @Test
    @DisplayName("공고 본문은 볼 수 없는 공고에 404 RECRUITING-0002를 응답한다")
    void noticeDetailIsNotFoundForUnavailableNotice() throws Exception {
        // given
        School otherSchool = schoolFixture.학교("다른대학교");
        Long memberId = memberOf(school.getId());
        RecruitingSeason otherSeason = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), otherSchool.getId()));
        RecruitingRound otherSchoolRound = savePublishedRound(RecruitingRound.createRegular(
            otherSeason, configuration(now.minus(Duration.ofDays(1)))
        ));

        // when & then
        getNotice(memberId, otherSchoolRound.getId())
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("RECRUITING-0002"));
    }

    @Test
    @DisplayName("로그인하지 않아도 진행 중 탭에 전체 학교 공고를 학교마다 1건씩, 초안 없이 카드와 페이지 정보로 응답한다")
    void returnsPublicOpenNoticesWithoutLogin() throws Exception {
        // given
        School otherSchool = schoolFixture.학교("다른대학교");
        RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), school.getId()));
        RecruitingSeason otherSeason = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), otherSchool.getId()));
        RecruitingRound closingSoon = savePublishedRound(RecruitingRound.createRegular(
            season, "11기 본모집", configuration(now.minus(Duration.ofDays(3)))));
        RecruitingRound closingLater = savePublishedRound(RecruitingRound.createRegular(
            otherSeason, "다른대학교 11기 본모집", configuration(now.minus(Duration.ofDays(1)))));
        saveRoundPort.save(RecruitingRound.createAdditional(
            otherSeason, 1, "작성 중인 추가모집", configuration(now.minus(Duration.ofDays(1)))));

        // when & then
        mockMvc.perform(get(PUBLIC_PATH).param("status", "OPEN"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.generation").value(gisu.getGeneration()))
            .andExpect(jsonPath("$.result.page").value(1))
            .andExpect(jsonPath("$.result.totalPages").value(1))
            .andExpect(jsonPath("$.result.notices.length()").value(2))
            .andExpect(jsonPath("$.result.notices[0].noticeId").value(closingSoon.getId()))
            .andExpect(jsonPath("$.result.notices[0].title").value("11기 본모집"))
            .andExpect(jsonPath("$.result.notices[0].schoolName").value("UMC대학교"))
            .andExpect(jsonPath("$.result.notices[0].recruitableTracks[0]").value(TRACK.name()))
            .andExpect(jsonPath("$.result.notices[0].documentEndAt")
                .value(now.plus(Duration.ofDays(4)).toString()))
            .andExpect(jsonPath("$.result.notices[1].noticeId").value(closingLater.getId()))
            .andExpect(jsonPath("$.result.notices[1].schoolName").value("다른대학교"));
    }

    @Test
    @DisplayName("로그인하지 않아도 마감 탭에 운영진이 닫은 공고를 응답한다")
    void returnsPublicClosedNoticesWithoutLogin() throws Exception {
        // given
        RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), school.getId()));
        RecruitingRound closed = saveClosedRound(RecruitingRound.createRegular(
            season, "11기 본모집", configuration(now.minus(Duration.ofDays(30)))));
        savePublishedRound(RecruitingRound.createAdditional(
            season, 1, "11기 추가모집 1차", configuration(now.minus(Duration.ofDays(1)))));

        // when & then
        mockMvc.perform(get(PUBLIC_PATH).param("status", "CLOSED").param("page", "9"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.page").value(1))
            .andExpect(jsonPath("$.result.totalPages").value(1))
            .andExpect(jsonPath("$.result.notices.length()").value(1))
            .andExpect(jsonPath("$.result.notices[0].noticeId").value(closed.getId()));
    }

    @Test
    @DisplayName("비로그인 목록은 status가 없거나 OPEN·CLOSED가 아니면 400을 응답한다")
    void publicNoticesRequireValidStatus() throws Exception {
        // when & then
        mockMvc.perform(get(PUBLIC_PATH)).andExpect(status().isBadRequest());
        mockMvc.perform(get(PUBLIC_PATH).param("status", "DRAFT")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("비로그인 목록은 학교·공고 수와 상관없이 기수·공고·학교 상세(학교·링크) 4번만 조회한다")
    void publicNoticesUseFixedNumberOfQueries() {
        // given
        for (int i = 0; i < 8; i++) {
            School each = schoolFixture.학교("학교" + i);
            RecruitingSeason season = saveSeasonPort.save(RecruitingSeason.create(gisu.getId(), each.getId()));
            savePublishedRound(RecruitingRound.createRegular(season, configuration(now.minus(Duration.ofHours(i + 1)))));
        }

        // when
        QueryStatsHolder.init();
        try {
            RecruitingPublicNoticesV2Info result = listPublicNoticesUseCase.listPublicNotices(
                RecruitingNoticeStatus.OPEN, 1);

            // then
            assertThat(result.notices()).hasSize(6);
            assertThat(QueryStatsHolder.getQueryCount()).isEqualTo(4);
        } finally {
            QueryStatsHolder.clear();
        }
    }

    private Long memberOf(Long schoolId) {
        return saveMemberPort.save(Member.create("지원자", "지원자", "applicant@test.com", schoolId, null)).getId();
    }

    private RecruitingRound savePublishedRound(RecruitingRound round) {
        round.open();
        RecruitingRound saved = saveRoundPort.save(round);
        RecruitingApplicationForm form = RecruitingApplicationForm.create(saved, 1L);
        form.publish(List.of(TRACK));
        saveApplicationFormPort.save(form);
        return saved;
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

    private RecruitingRound saveClosedRound(RecruitingRound round) {
        round.open();
        RecruitingRound saved = saveRoundPort.save(round);
        RecruitingApplicationForm form = RecruitingApplicationForm.create(saved, 1L);
        form.publish(List.of(TRACK));
        form.close();
        saveApplicationFormPort.save(form);
        saved.close();
        return saveRoundPort.save(saved);
    }

    private ResultActions getAsMember(Long memberId) throws Exception {
        return getAs(PATH, memberId);
    }

    private ResultActions getNotice(Long memberId, Long noticeId) throws Exception {
        return getAs(NOTICE_PATH.replace("{noticeId}", String.valueOf(noticeId)), memberId);
    }

    private ResultActions getAs(String path, Long memberId) throws Exception {
        given(jwtTokenProvider.validateAccessToken(TOKEN)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(memberId);
        given(jwtTokenProvider.getRolesFromAccessToken(TOKEN)).willReturn(List.of());
        return mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN));
    }
}
