package com.umc.product.recruiting.adapter.in.web.v2;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

class RecruitingSchoolV2ApiIntegrationTest extends IntegrationTestSupport {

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
    @DisplayName("미배정 학교를 등록하고 해당 기수의 참여만 해제한다")
    void registersAndRemovesParticipation() throws Exception {
        var registered = mockMvc.perform(post(path + "/schools").headers(headers())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"schoolName":"테스트학교","shortName":"테스트"}
                    """))
            .andExpect(status().isCreated())
            .andReturn();
        long id = mapper.readTree(registered.getResponse().getContentAsString())
            .path("result").path("schoolId").asLong();

        mockMvc.perform(get(path + "/schools").headers(headers()).param("keyword", "테스트"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.schools[0].schoolId").value(id));
        mockMvc.perform(delete(path + "/schools/" + id).headers(headers()))
            .andExpect(status().isNoContent());
        mockMvc.perform(get(path + "/schools/" + id).headers(headers()))
            .andExpect(status().isNotFound());
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        return headers;
    }
}
