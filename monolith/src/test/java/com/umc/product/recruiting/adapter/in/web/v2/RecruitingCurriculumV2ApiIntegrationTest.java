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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.domain.MemberSystemRoleType;
import com.umc.product.support.IntegrationTestSupport;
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

    private Long gisuId;

    private String path;

    @BeforeEach
    void prepare() {
        maintenance.refresh();
        gisuId = gisus.비활성_기수(1635L).getId();
        path = "/api/v2/recruiting/admin/gisus/" + gisuId;
        Long adminId = members.일반("recruiting-settings-admin").getId();
        members.시스템_역할_부여(adminId, MemberSystemRoleType.SUPER_ADMIN);
        given(jwtTokenProvider.validateAccessToken(TOKEN)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(adminId);
        given(jwtTokenProvider.getRolesFromAccessToken(TOKEN)).willReturn(List.of());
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

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        return headers;
    }
}
