package com.umc.product.recruiting.adapter.in.web.v2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.command.ManageCurriculumUseCase;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.EditCurriculumCommand;
import com.umc.product.curriculum.application.port.out.CurriculumSettingsLockPort;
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

    @Autowired
    private ManageCurriculumUseCase manageCurriculum;

    @Autowired
    private CurriculumSettingsLockPort locks;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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

    @Test
    @DisplayName("활동 파트의 주니어와 시니어를 함께 저장하고 다른 파트의 버전과 내용을 유지한다")
    void 활동_파트별_커리큘럼을_함께_저장한다() throws Exception {
        activityParts.saveAll(gisuId, List.of("PM", "Design"));
        var parts = activityParts.listByGisuId(gisuId);
        var endpoint = path + "/activity-parts/" + parts.get(0).partId() + "/curriculums";
        var otherEndpoint = path + "/activity-parts/" + parts.get(1).partId() + "/curriculums";
        String revision = readActivityRevision(endpoint);
        String otherRevision = readActivityRevision(otherEndpoint);
        String body = """
            {"revision":"%s","curriculums":[{"title":"주니어","weeks":[]},{"title":"시니어","weeks":[]}]}
            """.formatted(revision);
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.curriculums[0].title").value("주니어"))
            .andExpect(jsonPath("$.result.curriculums[1].title").value("시니어"));
        mockMvc.perform(get(otherEndpoint).headers(headers()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.revision").value(otherRevision))
            .andExpect(jsonPath("$.result.curriculums").isEmpty());
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("기존 커리큘럼 수정은 같은 활동 파트의 저장 잠금이 풀릴 때까지 기다린다")
    void 기존_수정과_활동_파트_저장이_같은_잠금을_사용한다() throws Exception {
        activityParts.saveAll(gisuId, List.of("PM"));
        Long partId = activityParts.listByGisuId(gisuId).getFirst().partId();
        String endpoint = path + "/activity-parts/" + partId + "/curriculums";
        String body = """
            {"revision":"%s","curriculums":[{"title":"기존 과정","weeks":[]}]}
            """.formatted(readActivityRevision(endpoint));
        var response = mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk()).andReturn();
        var result = mapper.readTree(response.getResponse().getContentAsString()).path("result");
        Long curriculumId = result.path("curriculums").get(0).path("curriculumId").asLong();
        var command = EditCurriculumCommand.builder().curriculumId(curriculumId).title("수정 과정").build();
        var tx = new TransactionTemplate(transactionManager);

        try (var executor = Executors.newSingleThreadExecutor()) {
            tx.executeWithoutResult(status -> {
                locks.lockActivityPart(gisuId, partId);
                var edit = executor.submit(() -> tx.executeWithoutResult(editStatus -> {
                    jdbcTemplate.execute("SET LOCAL lock_timeout = '500ms'");
                    manageCurriculum.edit(command);
                }));

                assertThatThrownBy(() -> edit.get(5, TimeUnit.SECONDS))
                    .rootCause().isInstanceOfSatisfying(SQLException.class,
                        sql -> assertThat(sql.getSQLState()).isEqualTo("55P03"));
            });
        }

        manageCurriculum.edit(command);
        String stale = """
            {"revision":"%s","curriculums":[{"curriculumId":%d,"title":"오래된 제목","weeks":[]}]}
            """.formatted(result.path("revision").asText(), curriculumId);
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content(stale))
            .andExpect(status().isConflict());
        mockMvc.perform(get(endpoint).headers(headers()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.curriculums[0].title").value("수정 과정"));
    }

    private String readActivityRevision(String endpoint) throws Exception {
        var result = mockMvc.perform(get(endpoint).headers(headers())).andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).path("result").path("revision").asText();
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
