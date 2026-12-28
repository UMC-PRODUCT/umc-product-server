package com.umc.product.recruiting.adapter.in.web.v2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.application.port.out.SaveMemberPort;
import com.umc.product.member.domain.Member;
import com.umc.product.member.domain.MemberSystemRoleType;
import com.umc.product.organization.application.port.out.SchoolParticipationPort;
import com.umc.product.organization.domain.Gisu;
import com.umc.product.storage.application.port.in.command.dto.FileUploadInfo;
import com.umc.product.storage.application.port.out.SaveFileMetadataPort;
import com.umc.product.storage.application.port.out.dto.StorageObjectInfo;
import com.umc.product.storage.domain.FileMetadata;
import com.umc.product.storage.domain.enums.FileCategory;
import com.umc.product.storage.domain.enums.StorageProvider;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.ChallengerFixture;
import com.umc.product.support.fixture.ChallengerRoleFixture;
import com.umc.product.support.fixture.ChapterFixture;
import com.umc.product.support.fixture.GisuFixture;
import com.umc.product.support.fixture.MemberFixture;
import com.umc.product.support.fixture.SchoolFixture;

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

    @Autowired
    private SchoolFixture schoolFixture;

    @Autowired
    private ChallengerFixture challengers;

    @Autowired
    private ChallengerRoleFixture roles;

    @Autowired
    private SchoolParticipationPort participation;

    @Autowired
    private SaveFileMetadataPort files;

    @Autowired
    private ChapterFixture chapters;

    @Autowired
    private SaveMemberPort saveMembers;

    private Gisu gisu;

    private Long gisuId;

    private Long adminId;

    private String path;

    @BeforeEach
    void prepare() {
        maintenance.refresh();
        gisu = gisus.비활성_기수(1635L);
        gisuId = gisu.getId();
        path = "/api/v2/recruiting/admin/gisus/" + gisuId;
        adminId = members.일반("recruiting-settings-admin").getId();
        members.시스템_역할_부여(adminId, MemberSystemRoleType.SUPER_ADMIN);
        given(jwtTokenProvider.validateAccessToken(TOKEN)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(adminId);
        given(jwtTokenProvider.getRolesFromAccessToken(TOKEN)).willReturn(List.of());
    }

    @ParameterizedTest
    @CsvSource({"shortName,50", "remark,255", "title,255", "url,255"})
    void 신규_학교_등록_길이_경계를_검사한다(String field, int limit) throws Exception {
        String endpoint = path + "/schools";
        var body = mapper.createObjectNode().put("schoolName", "경계 학교").put("logoFileId", saveUploadedLogo(adminId));
        var link = body.putArray("links").addObject().put("type", "INSTAGRAM")
            .put("title", "홈").put("url", "https://a.kr");
        var target = field.equals("title") || field.equals("url") ? link : body;

        target.put(field, "🌱".repeat(limit + 1));
        mockMvc.perform(post(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON-400"));

        target.put(field, "🌱".repeat(limit));
        mockMvc.perform(post(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)))
            .andExpect(status().isCreated());
    }

    @Test
    void 특수_공백만_있는_학교명은_등록과_수정에서_거부한다() throws Exception {
        Long id = schoolFixture.학교("기존 학교").getId();
        participation.register(gisuId, id);
        String logo = saveUploadedLogo(adminId);
        for (String name : List.of("\u00a0", "\u2007", "\u202f", "\u3000 \u00a0")) {
            var body = mapper.createObjectNode().put("schoolName", name);
            mockMvc.perform(patch(path + "/schools/" + id).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON-400"));
            body.put("logoFileId", logo);
            mockMvc.perform(post(path + "/schools").headers(headers()).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON-400"));
        }
    }

    @Test
    void 학교_수정은_공백과_NUL을_거절하고_기수별_설정의_긴_값은_허용한다() throws Exception {
        Long id = schoolFixture.학교("기존 학교").getId();
        participation.register(gisuId, id);
        String endpoint = path + "/schools/" + id;
        var body = mapper.createObjectNode();
        for (String name : List.of("\u3000", "이름" + (char) 0)) {
            body.put("schoolName", name);
            mockMvc.perform(patch(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON-400"));
        }

        body.remove("schoolName");
        body.put("shortName", "a".repeat(51)).put("remark", "a".repeat(256));
        var link = body.putArray("links").addObject().put("type", "INSTAGRAM").put("title", "a".repeat(256));
        link.put("url", "주소" + (char) 0);
        mockMvc.perform(patch(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON-400"));

        link.put("url", "a".repeat(256));
        mockMvc.perform(patch(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)))
            .andExpect(status().is2xxSuccessful());
    }

    @Test
    @DisplayName("미배정 학교를 등록하고 해당 기수의 참여만 해제한다")
    void registersAndRemovesParticipation() throws Exception {
        String logoId = saveUploadedLogo(adminId);
        var registered = mockMvc.perform(post(path + "/schools").headers(headers())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"schoolName":"테스트학교","shortName":"테스트","logoFileId":"%s"}
                    """.formatted(logoId)))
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

    @Test
    @DisplayName("학교 운영진은 자기 학교의 로고를 편집하고 다른 학교·기수의 설정은 편집하지 못한다")
    void schoolStaffCanEditOnlyOwnSchoolInGisu() throws Exception {
        Long schoolId = schoolFixture.학교("본인 학교").getId();
        Long otherSchoolId = schoolFixture.학교("다른 학교").getId();
        Long otherGisuId = gisus.비활성_기수(1636L).getId();
        participation.register(gisuId, schoolId);
        participation.register(gisuId, otherSchoolId);
        participation.register(otherGisuId, schoolId);

        Long staffId = members.일반("school-staff").getId();
        var challenger = challengers.챌린저(staffId, ChallengerPart.WEB_PRODUCT_ENGINEER, gisuId);
        String roleId = roles.학교_기타_운영진(challenger.getId(), null, schoolId, gisuId).getId().toString();
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(staffId);

        String logoId = saveUploadedLogo(staffId);
        String logoConfirmation = path + "/school-logo-uploads/" + logoId + "/confirmation";
        mockMvc.perform(put(logoConfirmation).headers(headers())
                .param("challengerRoleId", roleId).param("schoolId", schoolId.toString()))
            .andExpect(status().isOk());
        mockMvc.perform(put(logoConfirmation).headers(headers())
                .param("challengerRoleId", roleId).param("schoolId", otherSchoolId.toString()))
            .andExpect(status().isForbidden());
        mockMvc.perform(post(path + "/school-logo-uploads").headers(headers()).param("challengerRoleId", roleId)
                .param("schoolId", schoolId.toString()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"fileName":"logo.svg","contentType":"text/html","fileSize":100}
                    """))
            .andExpect(status().isBadRequest());
        String svgKey = "public/school-logo/new-logo.svg";
        given(storagePort.generateStorageKey(eq(FileCategory.SCHOOL_LOGO), anyString(), eq("svg")))
            .willReturn(svgKey);
        given(storagePort.generateUploadUrl(eq(svgKey), eq("image/svg+xml"), eq(100L), anyLong()))
            .willReturn(new FileUploadInfo(null, "https://example.com/upload", "PUT",
                Map.of("Content-Disposition", "attachment"), LocalDateTime.now().plusMinutes(15)));
        given(storagePort.findObjectInfoByStorageKey(svgKey))
            .willReturn(Optional.of(StorageObjectInfo.of(svgKey, 100L, "image/svg+xml")));
        var prepared = mockMvc.perform(post(path + "/school-logo-uploads").headers(headers())
                .param("challengerRoleId", roleId)
                .param("schoolId", schoolId.toString()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"fileName":"logo.svg","contentType":"image/svg+xml","fileSize":100}
                    """))
            .andExpect(status().isOk()).andReturn();
        String svgFileId = mapper.readTree(prepared.getResponse().getContentAsString())
            .path("result").path("fileId").asText();
        mockMvc.perform(put(path + "/school-logo-uploads/" + svgFileId + "/confirmation").headers(headers())
                .param("challengerRoleId", roleId)
                .param("schoolId", schoolId.toString()))
            .andExpect(status().isOk());

        mockMvc.perform(get(path + "/schools/" + otherSchoolId).headers(headers()).param("challengerRoleId", roleId))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.canEdit").value(false));

        String target = path + "/schools/" + schoolId;
        String patch = """
            {"shortName":"수정됨","logoFileId":"%s","links":[{"title":"홈페이지","type":"INSTAGRAM","url":"https://example.com"}]}
            """.formatted(logoId);
        mockMvc.perform(patch(target).headers(headers())
                .param("challengerRoleId", roleId).contentType(MediaType.APPLICATION_JSON).content(patch))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.logoImageUrl").value("https://example.com/logo.png"))
            .andExpect(jsonPath("$.result.links[0].title").value("홈페이지"));
        mockMvc.perform(get(target).headers(headers()).param("challengerRoleId", roleId))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.canEdit").value(true));
        mockMvc.perform(delete(target).headers(headers())
                .param("challengerRoleId", roleId)).andExpect(status().isForbidden());

        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(adminId);
        String otherGisuSchool = "/api/v2/recruiting/admin/gisus/" + otherGisuId + "/schools/" + schoolId;
        mockMvc.perform(get(otherGisuSchool).headers(headers()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.logoImageUrl").doesNotExist());

        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(staffId);
        mockMvc.perform(patch(target).headers(headers())
                .param("challengerRoleId", roleId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"removeLogo\":true,\"links\":[]}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.logoImageUrl").doesNotExist())
            .andExpect(jsonPath("$.result.links").isEmpty());
    }

    @Test
    @DisplayName("기존 기수 삭제 API는 해당 기수의 학교 참여만 함께 정리한다")
    void deletesOnlyParticipationForDeletedGisu() throws Exception {
        Long schoolId = schoolFixture.학교("두 기수 참여 학교").getId();
        Long otherGisuId = gisus.비활성_기수(1636L).getId();
        participation.register(gisuId, schoolId);
        participation.register(otherGisuId, schoolId);

        mockMvc.perform(delete("/api/v1/gisu/" + gisuId).headers(headers()))
            .andExpect(status().isOk());

        mockMvc.perform(get(path + "/schools").headers(headers())).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v2/recruiting/admin/gisus/" + otherGisuId + "/schools/" + schoolId)
                .headers(headers()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.schoolId").value(schoolId));
    }

    @Test
    @DisplayName("여러 직책을 가진 지부장이 지부장으로 요청하면 본인 학교만 수정한다")
    void 지부장은_같은_지부에서도_본인_학교만_수정한다() throws Exception {
        // given
        var chapter = chapters.지부(gisu, "권한 검증 지부");
        Long ownSchoolId = schoolFixture.지부에_소속된_학교("본인 학교", chapter).getId();
        Long otherSchoolId = schoolFixture.지부에_소속된_학교("같은 지부의 다른 학교", chapter).getId();
        Long unassignedSchoolId = schoolFixture.학교("참여 해제 대상").getId();
        participation.register(gisuId, ownSchoolId);
        participation.register(gisuId, otherSchoolId);
        participation.register(gisuId, unassignedSchoolId);
        Long memberId = saveMembers.save(Member.create("지부장", "지부장", "chapter-president@test.com",
            ownSchoolId, null)).getId();
        var challenger = challengers.챌린저(memberId, ChallengerPart.WEB_PRODUCT_ENGINEER, gisuId);
        String chapterRoleId = roles.지부장(challenger.getId(), chapter.getId(), gisuId).getId().toString();
        String centralRoleId = roles.중앙운영사무국_일반_운영진(challenger.getId(), gisuId).getId().toString();
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(memberId);
        String ownSchool = path + "/schools/" + ownSchoolId;
        String otherSchool = path + "/schools/" + otherSchoolId;
        String patchBody = "{\"shortName\":\"수정됨\"}";

        // when & then
        mockMvc.perform(get(ownSchool).headers(headers()).param("challengerRoleId", chapterRoleId))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.canEdit").value(true));
        mockMvc.perform(get(otherSchool).headers(headers()).param("challengerRoleId", chapterRoleId))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.canEdit").value(false));
        mockMvc.perform(patch(ownSchool).headers(headers()).param("challengerRoleId", chapterRoleId)
                .contentType(MediaType.APPLICATION_JSON).content(patchBody))
            .andExpect(status().isOk());
        mockMvc.perform(patch(otherSchool).headers(headers()).param("challengerRoleId", chapterRoleId)
                .contentType(MediaType.APPLICATION_JSON).content(patchBody))
            .andExpect(status().isForbidden());
        mockMvc.perform(post(path + "/school-logo-uploads").headers(headers())
                .param("challengerRoleId", chapterRoleId).param("schoolId", otherSchoolId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileName\":\"logo.png\",\"contentType\":\"image/png\",\"fileSize\":100}"))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete(path + "/schools/" + unassignedSchoolId).headers(headers())
                .param("challengerRoleId", centralRoleId))
            .andExpect(status().isNoContent());
    }

    @Test
    void 같은_버전의_동시_수정은_하나만_저장하고_오래된_참여_해제를_거부한다() throws Exception {
        // given
        Long id = schoolFixture.학교("동시 수정 학교").getId();
        participation.register(gisuId, id);
        String endpoint = path + "/schools/" + id;
        String revision = getRevision(endpoint);
        mockMvc.perform(get(path + "/schools").headers(headers()))
            .andExpect(jsonPath("$.result.schools[0].revision").value(revision));

        // when
        var start = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> changeName(start, endpoint, revision, "첫번째"));
            var second = executor.submit(() -> changeName(start, endpoint, revision, "두번째"));

            // then
            var a = first.get(15, TimeUnit.SECONDS);
            var b = second.get(15, TimeUnit.SECONDS);
            assertThat(List.of(a.getStatus(), b.getStatus())).containsExactlyInAnyOrder(200, 409);
            var saved = a.getStatus() == 200 ? a : b;
            var rejected = a.getStatus() == 409 ? a : b;
            assertThat(mapper.readTree(rejected.getContentAsByteArray()).path("code").asText())
                .isEqualTo("ORGANIZATION-0112");
            String next = mapper.readTree(saved.getContentAsByteArray()).path("result").path("revision").asText();
            assertThat(next).isNotBlank().isNotEqualTo(revision);
            mockMvc.perform(delete(endpoint).headers(headers()).param("revision", revision))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORGANIZATION-0112"));
            mockMvc.perform(get(endpoint).headers(headers()))
                .andExpect(jsonPath("$.result.revision").value(next))
                .andExpect(jsonPath("$.result.shortName").value(a.getStatus() == 200 ? "첫번째" : "두번째"));
            mockMvc.perform(delete(endpoint).headers(headers()).param("revision", next))
                .andExpect(status().isNoContent());
        }
    }

    @Test
    void 재등록한_학교에는_해제_전_버전으로_저장할_수_없다() throws Exception {
        // given
        Long id = schoolFixture.학교("재등록 학교").getId();
        participation.register(gisuId, id);
        String endpoint = path + "/schools/" + id;
        String old = getRevision(endpoint);
        mockMvc.perform(delete(endpoint).headers(headers())).andExpect(status().isNoContent());

        // when
        var response = mockMvc.perform(post(path + "/schools").headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("schoolId", id))))
            .andExpect(status().isCreated()).andReturn().getResponse();

        // then
        String current = getRevision(endpoint);
        assertThat(current).isNotEqualTo(old)
            .isEqualTo(mapper.readTree(response.getContentAsByteArray()).path("result").path("revision").asText());
        mockMvc.perform(patch(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("revision", old, "shortName", "잘못된 수정"))))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORGANIZATION-0112"));
        assertThat(getRevision(endpoint)).isEqualTo(current);
    }

    @Test
    void 빈_버전과_잘못된_버전으로는_학교를_수정하거나_참여를_해제할_수_없다() throws Exception {
        // given
        Long id = schoolFixture.학교("버전 검증 학교").getId();
        participation.register(gisuId, id);
        String endpoint = path + "/schools/" + id;
        String revision = getRevision(endpoint);

        // when & then
        for (String invalid : List.of("", "   ", "invalid")) {
            mockMvc.perform(patch(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(Map.of("revision", invalid, "shortName", "수정"))))
                .andExpect(status().isBadRequest());
            mockMvc.perform(delete(endpoint).headers(headers()).param("revision", invalid))
                .andExpect(status().isBadRequest());
            assertThat(getRevision(endpoint)).isEqualTo(revision);
        }
    }

    private String getRevision(String endpoint) throws Exception {
        var result = mockMvc.perform(get(endpoint).headers(headers())).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.revision").isNotEmpty()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsByteArray()).path("result").path("revision").asText();
    }

    private MockHttpServletResponse changeName(CyclicBarrier start, String endpoint, String revision, String name)
        throws Exception {
        start.await(10, TimeUnit.SECONDS);
        return mockMvc.perform(patch(endpoint).headers(headers()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("revision", revision, "shortName", name))))
            .andReturn().getResponse();
    }

    private String saveUploadedLogo(Long memberId) {
        String id = "school-logo-" + memberId;
        String key = "public/school-logo/" + id + ".png";
        var metadata = FileMetadata.builder().fileId(id).originalFileName("logo.png")
            .category(FileCategory.SCHOOL_LOGO).storageProvider(StorageProvider.AWS_S3)
            .storageKey(key).contentType("image/png").fileSize(100L).uploadedMemberId(memberId).build();
        metadata.markAsUploaded();
        files.save(metadata);
        given(storagePort.generateAccessUrl(eq(key), anyLong())).willReturn("https://example.com/logo.png");
        return id;
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        return headers;
    }
}
