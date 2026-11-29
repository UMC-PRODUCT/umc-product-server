package com.umc.product.notice.adapter.in.web;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.umc.product.authorization.application.port.in.command.EvictAuthoritySnapshotCacheUseCase;
import com.umc.product.form.application.port.in.query.GetVoteUseCase;
import com.umc.product.form.application.port.in.query.dto.VoteInfo;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.application.port.out.SaveMemberPort;
import com.umc.product.member.domain.Member;
import com.umc.product.notice.adapter.in.web.dto.request.AddNoticeVoteRequest;
import com.umc.product.notice.application.port.in.command.ManageNoticeContentUseCase;
import com.umc.product.notice.application.port.in.command.ManageNoticeVoteResponseUseCase;
import com.umc.product.notice.application.port.in.command.dto.SubmitNoticeVoteResponseCommand;
import com.umc.product.notice.application.port.out.SaveNoticePort;
import com.umc.product.notice.application.port.out.SaveNoticeTargetPort;
import com.umc.product.notice.domain.Notice;
import com.umc.product.notice.domain.NoticeTarget;
import com.umc.product.notice.domain.enums.NoticeTab;
import com.umc.product.storage.application.port.out.SaveFileMetadataPort;
import com.umc.product.storage.domain.FileMetadata;
import com.umc.product.storage.domain.enums.FileCategory;
import com.umc.product.storage.domain.enums.StorageProvider;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.ChallengerFixture;
import com.umc.product.support.fixture.ChapterFixture;
import com.umc.product.support.fixture.GisuFixture;
import com.umc.product.support.fixture.SchoolFixture;

class NoticeVoteParticipantsIntegrationTest extends IntegrationTestSupport {

    private static final String PROFILE_KEY = "public/profile/voter.png";
    private static final String PROFILE_URL = "https://example.com/" + PROFILE_KEY;

    @Autowired private GisuFixture gisuFixture;
    @Autowired private ChapterFixture chapterFixture;
    @Autowired private SchoolFixture schoolFixture;
    @Autowired private ChallengerFixture challengerFixture;
    @Autowired private SaveMemberPort members;
    @Autowired private SaveFileMetadataPort files;
    @Autowired private SaveNoticePort notices;
    @Autowired private SaveNoticeTargetPort targets;
    @Autowired private ManageNoticeContentUseCase contents;
    @Autowired private ManageNoticeVoteResponseUseCase responses;
    @Autowired private GetVoteUseCase votes;
    @Autowired private RefreshMaintenanceStateUseCase maintenance;
    @Autowired private EvictAuthoritySnapshotCacheUseCase authorityCache;
    @Autowired private Clock clock;

    private Long gisuId;
    private Long noticeId;
    private Long readerId;
    private Long authorId;
    private Long outsiderId;

    @BeforeEach
    void setUp() {
        maintenance.refresh();
        var gisu = gisuFixture.비활성_기수(1620L);
        gisuId = gisu.getId();
        Long schoolId = schoolFixture.지부에_소속된_학교("테스트학교", chapterFixture.지부(gisu, "테스트지부")).getId();
        readerId = members.save(Member.create("열람자", "열람자", "reader@example.com", schoolId, null)).getId();
        challengerFixture.웹(readerId, gisu.getId());
        authorId = members.save(Member.create("작성자", "참여자", "author@example.com", schoolId, "voter-image")).getId();
        outsiderId = members.save(Member.create("외부인", "외부인", "outside@example.com", schoolId, null)).getId();
        FileMetadata image = FileMetadata.builder().fileId("voter-image").originalFileName("voter.png")
            .storageKey(PROFILE_KEY).category(FileCategory.PROFILE_IMAGE).contentType("image/png")
            .fileSize(10L).storageProvider(StorageProvider.AWS_S3).uploadedMemberId(authorId).build();
        image.markAsUploaded();
        files.save(image);
        given(storagePort.generateAccessUrl(eq(PROFILE_KEY), anyLong())).willReturn(PROFILE_URL);
        authorityCache.evictByMemberIds(List.of(authorId, readerId, outsiderId));
        setUpToken("reader", readerId);
        setUpToken("outsider", outsiderId);

        noticeId = createNotice();
    }

    @AfterEach
    void clearAuthorityCache() {
        authorityCache.evictByMemberIds(List.of(authorId, readerId, outsiderId));
    }

    @Test
    @DisplayName("공지 열람자는 복수 선택한 회원의 프로필을 선택지마다 조회한다")
    void returnsParticipantsForEverySelectedOption() throws Exception {
        // given
        List<Long> options = createVote(false);
        submit(authorId, options.subList(0, 2));

        // when / then
        mockMvc.perform(participants("reader"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.options.length()").value(3))
            .andExpect(jsonPath("$.result.options[0].optionId").value(options.getFirst()))
            .andExpect(jsonPath("$.result.options[0].content").value("찬성"))
            .andExpect(jsonPath("$.result.options[0].participants.length()").value(1))
            .andExpect(jsonPath("$.result.options[0].participants[0].memberId").value(authorId))
            .andExpect(jsonPath("$.result.options[0].participants[0].name").value("작성자"))
            .andExpect(jsonPath("$.result.options[0].participants[0].nickname").value("참여자"))
            .andExpect(jsonPath("$.result.options[0].participants[0].profileImageUrl").value(PROFILE_URL))
            .andExpect(jsonPath("$.result.options[0].participants[0].organizationName").value("테스트학교"))
            .andExpect(jsonPath("$.result.options[1].participants[0].memberId").value(authorId))
            .andExpect(jsonPath("$.result.options[2].participants").isEmpty());
        mockMvc.perform(get("/api/v1/notices/{noticeId}", noticeId).header("Authorization", "Bearer reader"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.vote.options[0].selectedMemberIds[0]").value(authorId))
            .andExpect(jsonPath("$.result.vote.options[1].selectedMemberIds[0]").value(authorId));
    }

    @Test
    @DisplayName("선택지를 지정하면 해당 참여자만 반환하고 활동 지부명을 표시한다")
    void filtersParticipantsByOption() throws Exception {
        // given
        List<Long> options = createVote(false);
        submit(authorId, List.of(options.getFirst()));
        submit(readerId, List.of(options.get(1)));

        // when / then
        mockMvc.perform(participants("reader").param("optionId", options.get(1).toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.options.length()").value(1))
            .andExpect(jsonPath("$.result.options[0].optionId").value(options.get(1)))
            .andExpect(jsonPath("$.result.options[0].participants.length()").value(1))
            .andExpect(jsonPath("$.result.options[0].participants[0].memberId").value(readerId))
            .andExpect(jsonPath("$.result.options[0].participants[0].organizationName").value("테스트지부"));
    }

    @Test
    @DisplayName("익명 투표에 응답이 있어도 참여자 명단을 공개하지 않는다")
    void keepsAnonymousParticipantsPrivate() throws Exception {
        // given
        List<Long> options = createVote(true);
        submit(readerId, List.of(options.getFirst()));

        // when / then
        mockMvc.perform(participants("reader"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.result.options").doesNotExist());
        mockMvc.perform(get("/api/v1/notices/{noticeId}", noticeId).header("Authorization", "Bearer reader"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.vote.options[0].selectedMemberIds").isEmpty());
    }

    @Test
    @DisplayName("공지를 읽을 수 없는 회원은 실명 투표 명단도 볼 수 없다")
    void requiresNoticeReadAccess() throws Exception {
        // given
        List<Long> options = createVote(false);
        submit(readerId, List.of(options.getFirst()));

        // when / then
        mockMvc.perform(participants("outsider").param("optionId", options.getFirst().toString()))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.result.options").doesNotExist());
    }

    @Test
    @DisplayName("공지에 투표가 없거나 다른 투표의 선택지를 요청하면 404를 반환한다")
    void requiresLinkedVoteAndOption() throws Exception {
        // given / when / then
        mockMvc.perform(participants("reader")).andExpect(status().isNotFound());
        createVote(false);
        Long otherOptionId = createVote(createNotice(), false).getFirst();
        mockMvc.perform(participants("reader").param("optionId", otherOptionId.toString()))
            .andExpect(status().isNotFound());
    }

    private Long createNotice() {
        Long id = notices.save(Notice.create("투표 공지", "내용", authorId, false, false)).getId();
        targets.save(NoticeTarget.builder().noticeId(id).targetGisuId(gisuId)
            .targetNoticeTab(NoticeTab.CHALLENGER).targetChallengerPart(List.of()).build());
        return id;
    }

    private List<Long> createVote(boolean anonymous) {
        return createVote(noticeId, anonymous);
    }

    private List<Long> createVote(Long targetNoticeId, boolean anonymous) {
        Instant now = clock.instant();
        Long voteId = contents.addVote(new AddNoticeVoteRequest("일정 투표", anonymous, true,
            now.minusSeconds(60), now.plusSeconds(3600), List.of("찬성", "중립", "반대")).toCommand(authorId), targetNoticeId)
            .voteId();
        return votes.getVoteInfo(voteId, authorId).options().stream().map(VoteInfo.VoteOptionInfo::optionId).toList();
    }

    private void submit(Long memberId, List<Long> options) {
        responses.submit(SubmitNoticeVoteResponseCommand.builder().noticeId(noticeId).respondentMemberId(memberId)
            .selectedOptionIds(options).build());
    }

    private MockHttpServletRequestBuilder participants(String token) {
        return get("/api/v1/notices/{noticeId}/vote/participants", noticeId).header("Authorization", "Bearer " + token);
    }

    private void setUpToken(String token, Long memberId) {
        given(jwtTokenProvider.validateAccessToken(token)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(token)).willReturn(memberId);
        given(jwtTokenProvider.getRolesFromAccessToken(token)).willReturn(List.of());
    }
}
