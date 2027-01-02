package com.umc.product.recruiting.adapter.in.web.v2;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.domain.MemberSystemRoleType;
import com.umc.product.recruiting.application.port.out.RecruitingActivityPartPort;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.ChallengerFixture;
import com.umc.product.support.fixture.ChallengerRoleFixture;
import com.umc.product.support.fixture.GisuFixture;
import com.umc.product.support.fixture.MemberFixture;

class RecruitingCurriculumV2ApiIntegrationTest extends IntegrationTestSupport {

    private static final String TOKEN = "recruiting-admin-settings-token";

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private GisuFixture gisus;

    @Autowired
    private MemberFixture members;

    @Autowired
    private RefreshMaintenanceStateUseCase maintenance;

    @Autowired
    private ChallengerFixture challengers;

    @Autowired
    private ChallengerRoleFixture roles;

    @Autowired
    private RecruitingActivityPartPort activityParts;

    @MockitoSpyBean
    private Clock clock;

    private Long gisuId;

    private Long adminId;

    private String path;

    @BeforeEach
    void prepare() {
        maintenance.refresh();
        gisuId = gisus.비활성_기수(1635L).getId();
        path = "/api/v2/recruiting/admin/gisus/" + gisuId;
        adminId = members.일반("recruiting-settings-admin").getId();
        members.시스템_역할_부여(adminId, MemberSystemRoleType.SUPER_ADMIN);
        given(jwtTokenProvider.validateAccessToken(TOKEN)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(adminId);
        given(jwtTokenProvider.getRolesFromAccessToken(TOKEN)).willReturn(List.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {"커리큘럼", "워크북", "미션"})
    void 초안_제목에_NUL이_있으면_버전을_변경하지_않는다(String field) throws Exception {
        String endpoint = activityEndpoint();
        var body = mapper.createObjectNode().put("revision", "0");
        var curriculum = body.putArray("curriculums").addObject().put("title", "주니어");
        var workbook = curriculum.putArray("workbooks").addObject().put("title", "워크북");
        var mission = workbook.putArray("missions").addObject().put("title", "미션");
        var target = switch (field) {
            case "커리큘럼" -> curriculum;
            case "워크북" -> workbook;
            default -> mission;
        };

        target.put("title", "입력" + (char) 0);
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON-400"));

        target.put("title", "");
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("활동 파트 초안은 주차 없이 저장하고 순서와 버전을 유지한다")
    void savesActivityPartDraft() throws Exception {
        String endpoint = activityEndpoint();
        String draft = """
            {"revision":"0","curriculums":[{"title":"시니어","workbooks":[
              {"title":"워크북","missions":[{"title":"미션"}]}
            ]},{"title":"주니어","workbooks":[]}]}
            """;
        var saved = mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content(draft))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.updatedAt").isNotEmpty())
            .andExpect(jsonPath("$.result.curriculums[0].title").value("시니어"))
            .andExpect(jsonPath("$.result.curriculums[0].missionCount").value(1))
            .andExpect(jsonPath("$.result.curriculums[0].workbooks[0].workbookId").isNotEmpty())
            .andExpect(jsonPath("$.result.curriculums[1].title").value("주니어")).andReturn();
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content(draft))
            .andExpect(status().isConflict());
        var result = mapper.readTree(saved.getResponse().getContentAsString()).path("result");
        var replacement = mapper.createObjectNode().put("revision", result.path("revision").asText());
        replacement.putArray("curriculums").add(result.path("curriculums").get(1));
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(replacement)))
            .andExpect(status().isOk());
        mockMvc.perform(get(endpoint).headers(headers()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.curriculums.length()").value(1))
            .andExpect(jsonPath("$.result.curriculums[0].curriculumId")
                .value(result.path("curriculums").get(1).path("curriculumId").asText()));
    }

    @Test
    @DisplayName("다른 활동 파트의 커리큘럼 식별자로 항목을 저장할 수 없다")
    void rejectsCurriculumIdFromAnotherPart() throws Exception {
        String endpoint = activityEndpoint();
        var first = mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"revision":"0","curriculums":[{"title":"PM 과정","workbooks":[]}]}
                    """)).andExpect(status().isOk()).andReturn();
        var curriculum = mapper.readTree(first.getResponse().getContentAsString()).path("result").path("curriculums").get(0);
        Long otherPartId = activityParts.listByGisuId(gisuId).getLast().partId();
        var request = mapper.createObjectNode().put("revision", "0");
        request.putArray("curriculums").add(curriculum);
        mockMvc.perform(put(path + "/activity-parts/" + otherPartId + "/curriculums")
                .headers(headers()).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CURRICULUM-0041"));
    }

    @Test
    @DisplayName("학교 운영진은 활동 파트를 읽을 수 있고 초안을 저장할 수 없다")
    void schoolStaffCanOnlyReadActivityPart() throws Exception {
        String endpoint = activityEndpoint();
        var member = members.일반("activity-part-school");
        var challenger = challengers.챌린저(member.getId(), ChallengerPart.WEB_PRODUCT_ENGINEER, gisuId);
        String roleId = roles.학교_회장(challenger.getId(), 1L, gisuId).getId().toString();
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(member.getId());

        mockMvc.perform(get(endpoint).headers(headers()).param("challengerRoleId", roleId))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.canEdit").value(false));
        mockMvc.perform(put(endpoint).headers(headers()).param("challengerRoleId", roleId)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"revision":"0","curriculums":[]}
                    """))
            .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("예약한 편집본만 한국 시간 자정부터 읽기 전용 화면에 표시한다")
    void publishesSnapshotAtKoreanMidnight() throws Exception {
        String endpoint = activityEndpoint();
        Instant midnight = Instant.parse("2027-01-10T15:00:00Z");
        doReturn(midnight.minusNanos(1)).when(clock).instant();
        var saved = mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"revision":"0","curriculums":[{"title":"공개 버전","workbooks":[]}]}
                    """))
            .andExpect(status().isOk()).andReturn();
        String revision = mapper.readTree(saved.getResponse().getContentAsString()).path("result").path("revision").asText();
        String request = mapper.writeValueAsString(mapper.createObjectNode().put("revision", revision));
        for (int retry = 0; retry < 2; retry++) {
            mockMvc.perform(post(endpoint + "/publish").headers(headers()).contentType(MediaType.APPLICATION_JSON)
                    .content(request))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.revision").value(revision))
                .andExpect(jsonPath("$.result.effectiveAt").value(midnight.toString()));
        }
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content("""
                {"revision":"%s","curriculums":[{"title":"이후 수정","workbooks":[]}]}
                """.formatted(revision)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.pendingPublication.revision").value(revision));

        var reader = members.일반("activity-part-public-reader");
        var challenger = challengers.챌린저(reader.getId(), ChallengerPart.WEB_PRODUCT_ENGINEER, gisuId);
        String roleId = roles.학교_회장(challenger.getId(), 1L, gisuId).getId().toString();
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(reader.getId());
        doReturn(midnight.minusNanos(1)).when(clock).instant();
        mockMvc.perform(get(endpoint).headers(headers()).param("challengerRoleId", roleId))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.curriculums").isEmpty())
            .andExpect(jsonPath("$.result.pendingPublication").doesNotExist());
        doReturn(midnight).when(clock).instant();
        mockMvc.perform(get(endpoint).headers(headers()).param("challengerRoleId", roleId))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.curriculums[0].title").value("공개 버전"))
            .andExpect(jsonPath("$.result.currentPublication.revision").value(revision));

        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(adminId);
        var edited = mockMvc.perform(get(endpoint).headers(headers()))
            .andExpect(status().isOk()).andReturn();
        String editedRevision = mapper.readTree(edited.getResponse().getContentAsString())
            .path("result").path("revision").asText();
        Instant nextMidnight = midnight.plusSeconds(86_400);
        mockMvc.perform(post(endpoint + "/publish").headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(mapper.createObjectNode().put("revision", editedRevision))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.effectiveAt").value(nextMidnight.toString()));

        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(reader.getId());
        doReturn(nextMidnight.minusNanos(1)).when(clock).instant();
        mockMvc.perform(get(endpoint).headers(headers()).param("challengerRoleId", roleId))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.curriculums[0].title").value("공개 버전"));
        doReturn(nextMidnight).when(clock).instant();
        mockMvc.perform(get(endpoint).headers(headers()).param("challengerRoleId", roleId))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.curriculums[0].title").value("이후 수정"));
    }

    private String activityEndpoint() {
        activityParts.saveAll(gisuId, List.of("PM", "Design"));
        return path + "/activity-parts/" + activityParts.listByGisuId(gisuId).getFirst().partId() + "/curriculums";
    }

    @Test
    @DisplayName("빈 파트에서 커리큘럼을 저장하고 오래된 편집 버전은 거부한다")
    void createsCurriculumFromEmptyPart() throws Exception {
        String endpoint = path + "/curriculums/parts/WEB_PRODUCT_ENGINEER";
        var empty = mockMvc.perform(get(endpoint).headers(headers()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.curriculums").isEmpty())
            .andReturn();
        String revision = mapper.readTree(empty.getResponse().getContentAsString()).path("result")
            .path("revision").asText();
        String body = """
            {"revision":"%s","curriculums":[{"title":"테스트 과정","weeks":[
              {"weekNo":1,"extra":false,"title":"1주차","startAt":"2099-01-01T00:00:00Z",
               "endAt":"2099-01-08T00:00:00Z","workbooks":[{"title":"테스트 워크북","type":"MAIN"}]}
            ]}]}
            """.formatted(revision);

        var saved = mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.curriculums[0].weeks[0].workbooks[0].title").value("테스트 워크북"))
            .andReturn();
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isConflict());

        String savedRevision = mapper.readTree(saved.getResponse().getContentAsString()).path("result")
            .path("revision").asText();
        String remove = """
            {"revision":"%s","curriculums":[]}
            """.formatted(savedRevision);
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content(remove))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.curriculums").isEmpty());
    }

    @Test
    @DisplayName("학교 운영진이 저장 순서와 미션이 포함된 주차를 열람하고 편집은 거부된다")
    void readsOrderedCardsAndMissionsAsSchoolStaff() throws Exception {
        String endpoint = path + "/curriculums/parts/WEB_PRODUCT_ENGINEER";
        var empty = mockMvc.perform(get(endpoint).headers(headers()))
            .andExpect(status().isOk()).andReturn();
        String revision = mapper.readTree(empty.getResponse().getContentAsString()).path("result")
            .path("revision").asText();
        String draft = """
            {"revision":"%s","curriculums":[{"title":"웹 과정","weeks":[
              {"weekNo":2,"extra":false,"title":"두 번째 주차","startAt":"2099-01-08T00:00:00Z",
               "endAt":"2099-01-15T00:00:00Z","workbooks":[
                {"title":"제출 워크북","missions":[{"title":"링크 제출","missionType":"LINK","necessary":true}]},
                {"title":"기본 워크북","missions":[{"title":"개념 확인"}]}]},
              {"weekNo":1,"extra":false,"title":"첫 번째 주차","startAt":"2099-01-01T00:00:00Z",
               "endAt":"2099-01-08T00:00:00Z","workbooks":[]}
            ]}]}
            """.formatted(revision);
        var saved = mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(draft))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.curriculums[0].weeks[0].weekNo").value(2))
            .andReturn();
        var snapshot = mapper.readTree(saved.getResponse().getContentAsString()).path("result");
        var curriculum = snapshot.path("curriculums").get(0);
        var week = curriculum.path("weeks").get(0);
        var workbooks = week.path("workbooks");
        var reorderedWorkbooks = mapper.createArrayNode().add(workbooks.get(1)).add(workbooks.get(0));
        ((ObjectNode) week).set("workbooks", reorderedWorkbooks);
        var reordered = mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(snapshot.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.curriculums[0].weeks[0].workbooks[0].title").value("기본 워크북"))
            .andReturn();

        Long staffId = members.일반("curriculum-school-staff").getId();
        var challenger = challengers.챌린저(staffId, ChallengerPart.WEB_PRODUCT_ENGINEER, gisuId);
        String schoolRoleId = roles.학교_회장(challenger.getId(), 1L, gisuId).getId().toString();
        roles.중앙운영사무국_일반_운영진(challenger.getId(), gisuId);
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(staffId);

        mockMvc.perform(get(path + "/curriculums").headers(headers()).param("challengerRoleId", schoolRoleId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result[0].weeks[0].weekNo").value(2))
            .andExpect(jsonPath("$.result[0].weeks[0].workbookCount").value(2))
            .andExpect(jsonPath("$.result[0].weeks[0].missionCount").value(2));
        mockMvc.perform(get(path + "/curriculums/" + curriculum.path("curriculumId").asLong()).headers(headers())
                .param("challengerRoleId", schoolRoleId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.weeks[0].workbooks[0].missions[0].title").value("개념 확인"))
            .andExpect(jsonPath("$.result.weeks[0].workbooks[1].missions[0].title").value("링크 제출"));
        mockMvc.perform(get(endpoint).headers(headers())
                .param("challengerRoleId", schoolRoleId)).andExpect(status().isForbidden());
        mockMvc.perform(put(endpoint).headers(headers())
                .param("challengerRoleId", schoolRoleId).contentType(MediaType.APPLICATION_JSON).content(draft))
            .andExpect(status().isForbidden());

        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(adminId);
        var afterReorder = mapper.readTree(reordered.getResponse().getContentAsString()).path("result");
        var savedWorkbooks = (ArrayNode) afterReorder.path("curriculums").get(0).path("weeks").get(0).path("workbooks");
        savedWorkbooks.remove(0);
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(afterReorder.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.curriculums[0].weeks[0].workbooks.length()").value(1))
            .andExpect(jsonPath("$.result.curriculums[0].weeks[0].workbooks[0].missions[0].title").value("링크 제출"));
    }

    @Test
    @DisplayName("두 기존 주차 번호를 교환하고 최종 번호가 중복된 요청은 거부한다")
    void swapsWeekNumbersInOneSave() throws Exception {
        String endpoint = path + "/curriculums/parts/WEB_PRODUCT_ENGINEER";
        var empty = mockMvc.perform(get(endpoint).headers(headers())).andExpect(status().isOk()).andReturn();
        String revision = mapper.readTree(empty.getResponse().getContentAsString()).path("result")
            .path("revision").asText();
        String draft = """
            {"revision":"%s","curriculums":[{"title":"웹 과정","weeks":[
              {"weekNo":1,"extra":false,"title":"첫 주차","startAt":"2099-01-01T00:00:00Z",
               "endAt":"2099-01-08T00:00:00Z","workbooks":[]},
              {"weekNo":2,"extra":false,"title":"둘째 주차","startAt":"2099-01-08T00:00:00Z",
               "endAt":"2099-01-15T00:00:00Z","workbooks":[]}
            ]}]}
            """.formatted(revision);
        var saved = mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(draft)).andExpect(status().isOk()).andReturn();
        var snapshot = mapper.readTree(saved.getResponse().getContentAsString()).path("result");
        var weekList = (ArrayNode) snapshot.path("curriculums").get(0).path("weeks");
        var first = (ObjectNode) weekList.get(0);
        var second = (ObjectNode) weekList.get(1);
        long firstId = first.path("weekId").asLong();
        long secondId = second.path("weekId").asLong();
        first.put("weekNo", 2);

        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(snapshot.toString())).andExpect(status().isConflict());

        second.put("weekNo", 1);
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(snapshot.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.curriculums[0].weeks[0].weekId").value(firstId))
            .andExpect(jsonPath("$.result.curriculums[0].weeks[0].weekNo").value(2))
            .andExpect(jsonPath("$.result.curriculums[0].weeks[1].weekId").value(secondId))
            .andExpect(jsonPath("$.result.curriculums[0].weeks[1].weekNo").value(1));
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        return headers;
    }
}
