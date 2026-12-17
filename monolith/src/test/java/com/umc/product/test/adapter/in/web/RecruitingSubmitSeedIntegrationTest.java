package com.umc.product.test.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.support.IntegrationTestSupport;

@TestPropertySource(properties = "app.seed.enabled=true")
@Import(CheapPasswordEncoderConfig.class)
@DisplayName("리크루팅 제출 부하 테스트 시드")
class RecruitingSubmitSeedIntegrationTest extends IntegrationTestSupport {

    private static final String SEED_PATH = "/test/seed/recruiting/submit-spike";
    private static final String SUBMIT_PATH = "/api/v2/recruiting/applications";
    private static final String TOKEN = "recruiting-submit-seed-token";

    @Autowired
    private Clock clock;
    @Autowired
    private RefreshMaintenanceStateUseCase refreshMaintenanceStateUseCase;

    @BeforeEach
    void setUp() {
        refreshMaintenanceStateUseCase.refresh();
    }

    @Test
    @DisplayName("시드 회원이 응답의 예시 본문을 제출하면 201이고, 같은 회원이 다시 내면 409 RECRUITING-0301이다")
    void seededMembersCanSubmitExampleBodyOnce() throws Exception {
        // given
        Instant before = clock.instant();
        JsonNode seed = seed(2, 120);
        List<Long> memberIds = longs(seed.path("memberIds"));
        String body = objectMapper.writeValueAsString(seed.path("exampleSubmitBody"));

        // then
        assertThat(memberIds).hasSize(2).doesNotContain(seed.path("staffMemberId").asLong());
        assertThat(Instant.parse(seed.path("deadline").asText()))
            .isBetween(before.plus(Duration.ofSeconds(120)), clock.instant().plus(Duration.ofSeconds(120)));
        assertThat(seed.path("exampleSubmitBody").path("noticeId").asLong()).isEqualTo(seed.path("noticeId").asLong());

        // when & then
        submit(body, memberIds.get(0)).andExpect(status().isCreated())
            .andExpect(jsonPath("$.result.applicationState").value("SUBMITTED"));
        submit(body, memberIds.get(0)).andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RECRUITING-0301"));
        submit(body, memberIds.get(1)).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("부를 때마다 새 학교·공고·회원을 만들어 두 번 불러도 실패하지 않는다")
    void eachCallCreatesSeparateNotice() throws Exception {
        // when
        JsonNode first = seed(1, 60);
        JsonNode second = seed(1, 60);

        // then
        assertThat(second.path("schoolId").asLong()).isNotEqualTo(first.path("schoolId").asLong());
        assertThat(second.path("noticeId").asLong()).isNotEqualTo(first.path("noticeId").asLong());
        assertThat(longs(second.path("memberIds"))).doesNotContainAnyElementsOf(longs(first.path("memberIds")));
        assertThat(second.path("gisuId").asLong()).isEqualTo(first.path("gisuId").asLong());
    }

    private JsonNode seed(int memberCount, long deadlineSeconds) throws Exception {
        String response = mockMvc.perform(post(SEED_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"memberCount\":%d,\"deadlineSeconds\":%d}".formatted(memberCount, deadlineSeconds)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("result");
    }

    private ResultActions submit(String body, Long memberId) throws Exception {
        given(jwtTokenProvider.validateAccessToken(TOKEN)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(memberId);
        given(jwtTokenProvider.getRolesFromAccessToken(TOKEN)).willReturn(List.of());
        return mockMvc.perform(post(SUBMIT_PATH)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
    }

    private static List<Long> longs(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).map(JsonNode::asLong).toList();
    }
}
