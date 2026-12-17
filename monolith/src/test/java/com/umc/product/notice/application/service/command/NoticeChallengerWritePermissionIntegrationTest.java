package com.umc.product.notice.application.service.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import com.umc.product.authorization.application.port.out.SaveChallengerRolePort;
import com.umc.product.authorization.domain.ChallengerRole;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.common.domain.enums.ChallengerRoleType;
import com.umc.product.member.application.port.out.SaveMemberPort;
import com.umc.product.member.domain.Member;
import com.umc.product.notice.adapter.in.web.dto.request.CreateNoticeRequest;
import com.umc.product.notice.application.port.in.command.ManageNoticeUseCase;
import com.umc.product.notice.application.port.in.command.dto.CreateNoticeCommand;
import com.umc.product.notice.application.port.out.LoadNoticeTargetPort;
import com.umc.product.notice.domain.NoticeTargetInfo;
import com.umc.product.notice.domain.enums.NoticeTab;
import com.umc.product.notice.domain.exception.NoticeDomainException;
import com.umc.product.notice.domain.exception.NoticeErrorCode;
import com.umc.product.notification.application.event.FcmNotificationRequestedEvent;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.ChallengerFixture;
import com.umc.product.support.fixture.ChapterFixture;
import com.umc.product.support.fixture.GisuFixture;
import com.umc.product.support.fixture.SchoolFixture;

@DisplayName("중앙 직책의 챌린저 공지 작성 범위")
class NoticeChallengerWritePermissionIntegrationTest extends IntegrationTestSupport {

    @Autowired private ManageNoticeUseCase notices;
    @Autowired private LoadNoticeTargetPort targets;
    @Autowired private SaveChallengerRolePort roles;
    @Autowired private LoadGisuPort gisus;
    @Autowired private GisuFixture gisuFixture;
    @Autowired private ChapterFixture chapters;
    @Autowired private SchoolFixture schools;
    @Autowired private SaveMemberPort members;
    @Autowired private ChallengerFixture challengers;

    private Long activeGisuId;
    private Long previousGisuId;
    private Long chapterId;
    private Long schoolId;
    private Long authorSchoolId;
    private Long memberId;
    private Long challengerId;

    @BeforeEach
    void setUp() {
        var activeGisu = gisus.findActiveGisu().orElseGet(() -> gisuFixture.활성_기수(9711L));
        activeGisuId = activeGisu.getId();
        var previousGisu = gisuFixture.비활성_기수(10L);
        previousGisuId = previousGisu.getId();
        var chapter = chapters.지부(previousGisu);
        chapterId = chapter.getId();
        schoolId = schools.지부에_소속된_학교("공지 대상 학교", chapter).getId();
        authorSchoolId = schools.지부에_소속된_학교("작성자 학교", chapters.지부(activeGisu)).getId();
        memberId = members.save(Member.create("작성자", "작성자", "author@example.com", authorSchoolId, null)).getId();
        challengerId = challengers.웹(memberId, activeGisuId).getId();
    }

    @ParameterizedTest
    @EnumSource(value = ChallengerRoleType.class,
        names = {"CENTRAL_PRESIDENT", "CENTRAL_VICE_PRESIDENT", "CENTRAL_OPERATING_TEAM_MEMBER"})
    void 활성_기수_총괄단과_운영국원은_특정_기수의_조직과_파트를_지정하거나_전체_기수에_작성한다(ChallengerRoleType role) {
        // given
        roles.save(ChallengerRole.create(challengerId, role, null, null, activeGisuId));

        // when & then
        for (var parts : List.of(List.<ChallengerPart>of(), List.of(ChallengerPart.WEB_PRODUCT_ENGINEER))) {
            expectSaved(new NoticeTargetInfo(previousGisuId, null, null, parts, NoticeTab.CHALLENGER));
            expectSaved(new NoticeTargetInfo(previousGisuId, chapterId, null, parts, NoticeTab.CHALLENGER));
            expectSaved(new NoticeTargetInfo(previousGisuId, null, schoolId, parts, NoticeTab.CHALLENGER));
        }
        expectSaved(new NoticeTargetInfo(null, null, null, List.of(), NoticeTab.CHALLENGER));
        expectDenied(new NoticeTargetInfo(null, null, schoolId, List.of(), NoticeTab.CHALLENGER));
        expectDenied(new NoticeTargetInfo(activeGisuId, null, schoolId, List.of(), NoticeTab.SCHOOL_CORE));
    }

    @Test
    void 십기_학교_iOS_공지는_파트를_그대로_반환하고_해당_챌린저에게만_발송을_요청한다() throws Exception {
        // given
        roles.save(ChallengerRole.create(challengerId, ChallengerRoleType.CENTRAL_OPERATING_TEAM_MEMBER,
            null, null, activeGisuId));
        Long recipientId = registerChallenger("ios", schoolId, previousGisuId, ChallengerPart.IOS);
        registerChallenger("android", schoolId, previousGisuId, ChallengerPart.ANDROID);
        registerChallenger("other-gisu", schoolId, activeGisuId, ChallengerPart.IOS);
        registerChallenger("other-school", authorSchoolId, previousGisuId, ChallengerPart.IOS);
        setUpToken("author-token", memberId);
        setUpToken("reader-token", recipientId);
        var target = new NoticeTargetInfo(previousGisuId, null, schoolId, List.of(ChallengerPart.IOS),
            NoticeTab.CHALLENGER);
        var request = new CreateNoticeRequest("10기 iOS 공지", "내용", true, false, target, null);

        // when
        var result = mockMvc.perform(post("/api/v1/notices")
                .header("Authorization", "Bearer author-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(request)))
            .andExpect(status().isOk())
            .andReturn();
        long noticeId = objectMapper.readTree(result.getResponse().getContentAsByteArray())
            .requiredAt("/result/noticeId").asLong();

        // then
        mockMvc.perform(get("/api/v1/notices/{noticeId}", noticeId)
                .header("Authorization", "Bearer reader-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.targetInfo.targetParts").value(contains("IOS")));
        String payload = entityManager.createQuery(
            "select e.payload from EventOutbox e where e.eventType = 'notification.fcm.requested'", String.class)
            .getSingleResult();
        assertThat(objectMapper.readValue(payload, FcmNotificationRequestedEvent.class).memberIds())
            .containsExactly(recipientId);
    }

    @Test
    void 대상_기수와_지부_소속_기수가_다르면_400을_반환하고_공지를_저장하지_않는다() throws Exception {
        // given
        roles.save(ChallengerRole.create(challengerId, ChallengerRoleType.CENTRAL_OPERATING_TEAM_MEMBER,
            null, null, activeGisuId));
        setUpToken("notice-token", memberId);
        var target = new NoticeTargetInfo(activeGisuId, chapterId, null, List.of(), NoticeTab.CHALLENGER);
        var request = new CreateNoticeRequest("제목", "내용", true, false, target, null);

        // when & then
        mockMvc.perform(post("/api/v1/notices")
                .header("Authorization", "Bearer notice-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(request)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(NoticeErrorCode.INVALID_TARGET_SETTING.getCode()));
        assertThat(entityManager.createQuery("select count(n) from Notice n", Long.class).getSingleResult()).isZero();
    }

    @Test
    void 과거_운영국원이었던_현_교육국원은_전국_특정_기수_공지만_작성할_수_있다() {
        // given
        Long oldChallengerId = challengers.웹(memberId, previousGisuId).getId();
        roles.save(ChallengerRole.create(oldChallengerId, ChallengerRoleType.CENTRAL_OPERATING_TEAM_MEMBER,
            null, null, previousGisuId));
        roles.save(ChallengerRole.create(challengerId, ChallengerRoleType.CENTRAL_EDUCATION_TEAM_MEMBER,
            null, null, activeGisuId));

        // when & then
        expectSaved(new NoticeTargetInfo(previousGisuId, null, null, List.of(), NoticeTab.CHALLENGER));
        expectDenied(new NoticeTargetInfo(previousGisuId, chapterId, null, List.of(), NoticeTab.CHALLENGER));
        expectDenied(new NoticeTargetInfo(previousGisuId, null, schoolId, List.of(), NoticeTab.CHALLENGER));
        expectDenied(new NoticeTargetInfo(null, null, null, List.of(), NoticeTab.CHALLENGER));
    }

    @Test
    void 학교_회장을_겸임한_교육국원은_본교_작성_권한을_유지한다() {
        // given
        roles.save(ChallengerRole.create(challengerId, ChallengerRoleType.CENTRAL_EDUCATION_TEAM_MEMBER,
            null, null, activeGisuId));
        roles.save(ChallengerRole.create(challengerId, ChallengerRoleType.SCHOOL_PRESIDENT,
            authorSchoolId, null, activeGisuId));

        // when & then
        expectSaved(new NoticeTargetInfo(activeGisuId, null, authorSchoolId, List.of(), NoticeTab.CHALLENGER));
        expectSaved(new NoticeTargetInfo(null, null, authorSchoolId, List.of(), NoticeTab.CHALLENGER));
        expectDenied(new NoticeTargetInfo(activeGisuId, null, schoolId, List.of(), NoticeTab.CHALLENGER));
    }

    @ParameterizedTest
    @CsvSource({"read-statics, $.result.unreadCount", "read-status, $.result.content.length()"})
    void 대상_학교의_관리_권한이_없는_중앙_운영국원은_본인_공지의_수신_현황만_조회한다(String path, String unreadCountPath) throws Exception {
        // given
        Long recipientId = members.save(Member.create("수신자", "수신자", "recipient@example.com", schoolId, null)).getId();
        challengers.웹(recipientId, previousGisuId);
        Long otherMemberId = members.save(Member.create("운영국원", "운영국원", "other@example.com", authorSchoolId, null))
            .getId();
        Long otherChallengerId = challengers.웹(otherMemberId, activeGisuId).getId();
        for (Long id : List.of(challengerId, otherChallengerId)) {
            roles.save(ChallengerRole.create(id, ChallengerRoleType.CENTRAL_OPERATING_TEAM_MEMBER,
                null, null, activeGisuId));
        }
        setUpToken("author-token", memberId);
        setUpToken("other-token", otherMemberId);
        Long noticeId = notices.createNotice(command(new NoticeTargetInfo(previousGisuId, null, schoolId,
            List.of(), NoticeTab.CHALLENGER)));

        // when & then
        String url = "/api/v1/notices/{noticeId}/" + path;
        mockMvc.perform(get(url, noticeId).header("Authorization", "Bearer author-token")
                .param("filterType", "ALL").param("status", "UNREAD"))
            .andExpect(status().isOk())
            .andExpect(jsonPath(unreadCountPath).value(1));
        mockMvc.perform(get(url, noticeId).header("Authorization", "Bearer other-token")
                .param("filterType", "ALL").param("status", "UNREAD"))
            .andExpect(status().isForbidden());
    }

    private Long registerChallenger(String name, Long targetSchoolId, Long gisuId, ChallengerPart part) {
        Long id = members.save(Member.create(name, name, name + "@example.com", targetSchoolId, null)).getId();
        challengers.챌린저(id, part, gisuId);
        return id;
    }

    private void setUpToken(String token, Long tokenMemberId) {
        given(jwtTokenProvider.validateAccessToken(token)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(token)).willReturn(tokenMemberId);
        given(jwtTokenProvider.getRolesFromAccessToken(token)).willReturn(List.of());
    }

    private void expectSaved(NoticeTargetInfo target) {
        Long noticeId = notices.createNotice(command(target));
        assertThat(targets.findByNoticeId(noticeId).map(NoticeTargetInfo::from)).contains(target);
    }

    private void expectDenied(NoticeTargetInfo target) {
        assertThatThrownBy(() -> notices.createNotice(command(target)))
            .isInstanceOf(NoticeDomainException.class)
            .extracting("baseCode").isEqualTo(NoticeErrorCode.NO_WRITE_PERMISSION);
    }

    private CreateNoticeCommand command(NoticeTargetInfo target) {
        return new CreateNoticeCommand(memberId, "제목", "내용", false, false, target, null);
    }
}
