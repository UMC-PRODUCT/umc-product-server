package com.umc.product.test.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import com.fasterxml.jackson.databind.JsonNode;
import com.umc.product.organization.domain.Chapter;
import com.umc.product.organization.domain.Gisu;
import com.umc.product.project.adapter.out.scheduler.MatchingRoundDeadlineScheduler;
import com.umc.product.project.application.port.out.LoadProjectMatchingRoundPort;
import com.umc.product.project.application.port.out.SaveProjectMatchingRoundPort;
import com.umc.product.project.domain.ProjectMatchingRound;
import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.ChapterFixture;
import com.umc.product.support.fixture.GisuFixture;

@TestPropertySource(properties = "app.seed.enabled=true")
class MatchingRoundBoardIntegrationTest extends IntegrationTestSupport {

    @Autowired private GisuFixture gisuFixture;
    @Autowired private ChapterFixture chapterFixture;
    @Autowired private SaveProjectMatchingRoundPort saveProjectMatchingRoundPort;
    @Autowired private LoadProjectMatchingRoundPort loadProjectMatchingRoundPort;
    @Autowired private MatchingRoundDeadlineScheduler scheduler;
    @Autowired private JdbcTemplate jdbcTemplate;

    private final List<Long> roundIds = new ArrayList<>();
    private Long chapterId;
    private Long first;
    private Long second;
    private Long design;

    @BeforeEach
    void registerRounds() {
        jdbcTemplate.update("UPDATE gisu SET is_active = false");
        Gisu active = gisuFixture.활성_기수(96L);
        Chapter chapter = chapterFixture.지부(active, "목록 지부");
        chapterId = chapter.getId();
        Instant base = Instant.now().plus(Duration.ofDays(3));
        design = register(chapter, MatchingType.PLAN_DESIGN, MatchingPhase.FIRST, base);
        first = register(chapter, MatchingType.PLAN_DEVELOPER, MatchingPhase.FIRST, base);
        second = register(chapter, MatchingType.PLAN_DEVELOPER, MatchingPhase.SECOND, base.plus(Duration.ofDays(2)));
        register(chapterFixture.지부(gisuFixture.비활성_기수(95L), "지난 기수 지부"), MatchingType.PLAN_DEVELOPER,
            MatchingPhase.FIRST, base);
    }

    @AfterEach
    void cancelTimers() {
        roundIds.forEach(scheduler::cancel);
    }

    @Test
    @DisplayName("활성 기수 차수만 지부·개발 매칭·디자인 매칭 순으로 묶고, 차수마다 지금 넘길 수 있는 단계를 알려 준다")
    void listsActiveGisuRoundsGroupedByTrackWithNextStep() throws Exception {
        // when
        JsonNode board = list();

        // then
        assertThat(board.path("observedAt").isTextual()).isTrue();
        assertThat(board.path("chapters")).hasSize(1);
        JsonNode chapter = board.path("chapters").get(0);
        assertThat(chapter.path("chapterId").asLong()).isEqualTo(chapterId);
        assertThat(chapter.path("name").asText()).isEqualTo("목록 지부");
        JsonNode developer = chapter.path("tracks").get(0);
        assertThat(developer.path("type").asText()).isEqualTo("PLAN_DEVELOPER");
        assertThat(chapter.path("tracks").get(1).path("type").asText()).isEqualTo("PLAN_DESIGN");
        assertThat(chapter.path("tracks").get(1).path("rounds").get(0).path("roundId").asLong()).isEqualTo(design);

        JsonNode firstRound = developer.path("rounds").get(0);
        JsonNode secondRound = developer.path("rounds").get(1);
        assertThat(firstRound.path("roundId").asLong()).isEqualTo(first);
        assertThat(firstRound.path("name").asText()).isEqualTo("FIRST");
        assertThat(firstRound.path("stage").asText()).isEqualTo("BEFORE_START");
        assertThat(firstRound.path("nextStep").asText()).isEqualTo("APPLICATION_START");
        assertThat(firstRound.path("waitUntil").isNull()).isTrue();
        assertThat(secondRound.path("roundId").asLong()).isEqualTo(second);
        assertThat(secondRound.path("nextStep").isNull()).isTrue();
        assertThat(secondRound.path("blockedReason").asText()).isEqualTo("PREVIOUS_UNPUBLISHED");
    }

    @Test
    @DisplayName("선발 마감으로 넘긴 차수는 자동 선발을 기다리는 단계로 보이고, 선발 마감 + 버퍼를 기다릴 시각으로 준다")
    void awaitingAutoDecisionRoundShowsWaitUntil() throws Exception {
        // given
        advance(first, "APPLICATION_START");
        advance(first, "APPLICATION_CLOSE");
        advance(first, "DECISION_DEADLINE");
        ProjectMatchingRound round = loadProjectMatchingRoundPort.getById(first);

        // when
        JsonNode firstRound = list().path("chapters").get(0).path("tracks").get(0).path("rounds").get(0);

        // then
        assertThat(firstRound.path("stage").asText()).isEqualTo("AWAITING_AUTO_DECISION");
        assertThat(firstRound.path("autoDecided").asBoolean()).isFalse();
        assertThat(firstRound.path("nextStep").isNull()).isTrue();
        assertThat(firstRound.path("blockedReason").asText()).isEqualTo("SERVER_WORKING");
        assertThat(Instant.parse(firstRound.path("waitUntil").asText()))
            .isEqualTo(round.getDecisionDeadline().plus(Duration.ofMinutes(1)));
    }

    @Test
    @DisplayName("QA 콘솔은 HTML 한 장으로 내려간다")
    void servesConsolePage() throws Exception {
        String body = mockMvc.perform(get("/test/console"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
            .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(body).contains("<title>매칭 리허설 QA 콘솔</title>");
    }

    private JsonNode list() throws Exception {
        String body = mockMvc.perform(get("/test/seed/matching/rounds"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).path("result");
    }

    private void advance(Long roundId, String step) throws Exception {
        mockMvc.perform(post("/test/seed/matching/rounds/{roundId}/advance", roundId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"step\": \"" + step + "\"}"))
            .andExpect(status().isOk());
    }

    private Long register(Chapter chapter, MatchingType type, MatchingPhase phase, Instant startsAt) {
        Instant endsAt = startsAt.plus(Duration.ofDays(1));
        Instant decisionDeadline = endsAt.plus(Duration.ofHours(2));
        ProjectMatchingRound round = saveProjectMatchingRoundPort.save(ProjectMatchingRound.create(
            phase.name(), null, type, phase, chapter.getId(),
            startsAt, endsAt, decisionDeadline, decisionDeadline.plus(Duration.ofHours(1))));
        roundIds.add(round.getId());
        return round.getId();
    }
}
