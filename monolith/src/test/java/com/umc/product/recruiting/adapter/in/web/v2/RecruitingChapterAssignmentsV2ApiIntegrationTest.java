package com.umc.product.recruiting.adapter.in.web.v2;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.domain.MemberSystemRoleType;
import com.umc.product.organization.application.port.in.command.ManageSchoolUseCase;
import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand;
import com.umc.product.organization.application.port.out.SchoolParticipationPort;
import com.umc.product.organization.domain.Gisu;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.ChallengerFixture;
import com.umc.product.support.fixture.ChallengerRoleFixture;
import com.umc.product.support.fixture.ChapterFixture;
import com.umc.product.support.fixture.GisuFixture;
import com.umc.product.support.fixture.MemberFixture;

class RecruitingChapterAssignmentsV2ApiIntegrationTest extends IntegrationTestSupport {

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
    private ManageSchoolUseCase schools;

    @Autowired
    private SchoolParticipationPort participation;

    @Autowired
    private ChapterFixture chapters;

    @Autowired
    private ChallengerFixture challengers;

    @Autowired
    private ChallengerRoleFixture roles;

    private Gisu gisu;

    private Long gisuId;

    private String path;

    @BeforeEach
    void prepare() {
        maintenance.refresh();
        gisu = gisus.비활성_기수(1635L);
        gisuId = gisu.getId();
        path = "/api/v2/recruiting/admin/gisus/" + gisuId;
        Long adminId = members.일반("recruiting-settings-admin").getId();
        members.시스템_역할_부여(adminId, MemberSystemRoleType.SUPER_ADMIN);
        given(jwtTokenProvider.validateAccessToken(TOKEN)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(adminId);
        given(jwtTokenProvider.getRolesFromAccessToken(TOKEN)).willReturn(List.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {"길이 초과", "NUL"})
    void 잘못된_지부명은_배정_버전을_변경하지_않는다(String reason) throws Exception {
        String endpoint = path + "/chapter-assignments";
        var body = mapper.createObjectNode().put("revision", resultRevision(endpoint));
        body.putArray("deletedChapterIds");
        var chapter = body.putArray("chapters").addObject().put("temporaryKey", "new");
        chapter.putArray("schoolIds");

        chapter.put("name", reason.equals("NUL") ? "지부" + (char) 0 : "🌱".repeat(256));
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON-400"));

        chapter.put("name", "🌱".repeat(255));
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("임시 지부에 학교를 배정하고 오래된 편집 버전은 거부한다")
    void savesTemporaryChapterAndRejectsStaleRevision() throws Exception {
        long schoolId = schools.create(CreateSchoolCommand.builder().schoolName("배정 대상 학교").build());
        participation.register(gisuId, schoolId);
        String endpoint = path + "/chapter-assignments";
        String revision = resultRevision(endpoint);
        String body = """
            {"revision":"%s","chapters":[{"temporaryKey":"new-1","name":"테스트지부","schoolIds":[%d]}],
             "deletedChapterIds":[]}
            """.formatted(revision, schoolId);

        String duplicate = """
            {"revision":"%s","chapters":[
              {"temporaryKey":"new-1","name":"테스트지부","schoolIds":[%d]},
              {"temporaryKey":"new-2","name":"테스트지부2","schoolIds":[%d]}
            ],"deletedChapterIds":[]}
            """.formatted(revision, schoolId, schoolId);
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content(duplicate))
            .andExpect(status().isConflict());
        mockMvc.perform(get(endpoint).headers(headers()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.chapters").isEmpty())
            .andExpect(jsonPath("$.result.unassignedSchools[0].schoolId").value(schoolId));

        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.chapters[0].schools[0].schoolId").value(schoolId));
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("지부장은 자기 기수 배정판만 열람하고 중앙 운영국원은 배정을 저장할 수 있다")
    void chapterPresidentReadsAndCentralStaffWrites() throws Exception {
        var chapter = chapters.지부(gisu, "읽기 권한 테스트 지부");
        Long presidentId = members.일반("chapter-president").getId();
        Long presidentChallenger = challengers.챌린저(presidentId, ChallengerPart.WEB_PRODUCT_ENGINEER, gisuId)
            .getId();
        String chapterRoleId = roles.지부장(presidentChallenger, chapter.getId(), gisuId).getId().toString();
        String centralRoleId = roles.중앙운영사무국_일반_운영진(presidentChallenger, gisuId).getId().toString();
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(presidentId);

        String endpoint = path + "/chapter-assignments";
        var read = mockMvc.perform(get(endpoint).headers(headers()).param("challengerRoleId", chapterRoleId))
            .andExpect(status().isOk()).andReturn();
        String revision = mapper.readTree(read.getResponse().getContentAsString())
            .path("result").path("revision").asText();
        String body = """
            {"revision":"%s","chapters":[{"chapterId":%d,"name":"이름 변경","schoolIds":[]}],
             "deletedChapterIds":[]}
            """.formatted(revision, chapter.getId());
        mockMvc.perform(put(endpoint).headers(headers()).param("challengerRoleId", chapterRoleId)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden());
        Long otherGisuId = gisus.비활성_기수(1636L).getId();
        mockMvc.perform(get("/api/v2/recruiting/admin/gisus/" + otherGisuId + "/chapter-assignments")
                .headers(headers()).param("challengerRoleId", chapterRoleId))
            .andExpect(status().isForbidden());

        mockMvc.perform(put(endpoint).headers(headers()).param("challengerRoleId", centralRoleId)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.chapters[0].chapterName").value("이름 변경"));
    }

    @Test
    void 삭제된_지부장_직책은_거부하고_같은_회원의_유효한_중앙_직책은_허용한다() throws Exception {
        var chapter = chapters.지부(gisu, "삭제할 지부");
        Long memberId = members.일반("former-president").getId();
        Long challengerId = challengers.챌린저(memberId, ChallengerPart.WEB_PRODUCT_ENGINEER, gisuId).getId();
        String president = roles.지부장(challengerId, chapter.getId(), gisuId).getId().toString();
        String central = roles.중앙운영사무국_일반_운영진(challengerId, gisuId).getId().toString();
        String endpoint = path + "/chapter-assignments";
        String body = """
            {"revision":"%s","chapters":[],"deletedChapterIds":[%d]}
            """.formatted(resultRevision(endpoint), chapter.getId());
        mockMvc.perform(put(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk());

        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(memberId);
        mockMvc.perform(get(endpoint).headers(headers()).param("challengerRoleId", president))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("AUTHORIZATION-0002"));
        mockMvc.perform(get(path + "/schools").headers(headers()).param("challengerRoleId", president))
            .andExpect(status().isForbidden());
        mockMvc.perform(get(endpoint).headers(headers()).param("challengerRoleId", central))
            .andExpect(status().isOk());
    }

    private String resultRevision(String endpoint) throws Exception {
        var result = mockMvc.perform(get(endpoint).headers(headers())).andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).path("result").path("revision").asText();
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        return headers;
    }
}
