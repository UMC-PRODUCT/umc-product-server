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
import com.umc.product.organization.application.port.in.command.ManageSchoolUseCase;
import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand;
import com.umc.product.organization.application.port.out.SchoolParticipationPort;
import com.umc.product.support.IntegrationTestSupport;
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
