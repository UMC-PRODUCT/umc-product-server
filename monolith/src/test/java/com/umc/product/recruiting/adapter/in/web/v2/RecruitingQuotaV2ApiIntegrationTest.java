package com.umc.product.recruiting.adapter.in.web.v2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.umc.product.authorization.application.port.in.command.EvictAuthoritySnapshotCacheUseCase;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.domain.MemberSystemRoleType;
import com.umc.product.organization.domain.Chapter;
import com.umc.product.organization.domain.Gisu;
import com.umc.product.organization.domain.School;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.ChallengerFixture;
import com.umc.product.support.fixture.ChallengerRoleFixture;
import com.umc.product.support.fixture.ChapterFixture;
import com.umc.product.support.fixture.GisuFixture;
import com.umc.product.support.fixture.MemberFixture;
import com.umc.product.support.fixture.RecruitingSeasonFixture;
import com.umc.product.support.fixture.SchoolFixture;

@DisplayName("리크루팅 V2 TO 설정 API")
class RecruitingQuotaV2ApiIntegrationTest extends IntegrationTestSupport {

    private static final String QUOTA_PATH = "/api/v2/recruiting/admin/gisus/{gisuId}/quotas";
    private static final String PREVIEW_PATH = "/api/v2/recruiting/admin/gisus/{gisuId}/quota-previews";
    private static final String TOKEN = "quota-test-token";

    @Autowired private GisuFixture gisuFixture;
    @Autowired private ChapterFixture chapterFixture;
    @Autowired private SchoolFixture schoolFixture;
    @Autowired private MemberFixture memberFixture;
    @Autowired private ChallengerFixture challengerFixture;
    @Autowired private ChallengerRoleFixture challengerRoleFixture;
    @Autowired private RecruitingSeasonFixture recruitingSeasonFixture;
    @Autowired private RefreshMaintenanceStateUseCase refreshMaintenanceStateUseCase;
    @Autowired private EvictAuthoritySnapshotCacheUseCase evictAuthoritySnapshotCacheUseCase;

    private Gisu gisu;
    private Chapter chapter;
    private School school;
    private final List<Long> usedMemberIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        refreshMaintenanceStateUseCase.refresh();
        gisu = gisuFixture.비활성_기수();
        chapter = chapterFixture.지부(gisu);
        school = schoolFixture.지부에_소속된_학교(chapter);
    }

    @AfterEach
    void tearDown() {
        evictAuthoritySnapshotCacheUseCase.evictByMemberIds(usedMemberIds);
        usedMemberIds.clear();
    }

    // =========================================================================
    // GET /quotas
    // =========================================================================

    @Nested
    @DisplayName("GET 기수 TO 조회")
    class GetQuotas {

        @Test
        @DisplayName("슈퍼 어드민은 TO가 없어도 전체 지부 목록을 조회할 수 있다")
        void superAdminGetsAllChapters() throws Exception {
            Long memberId = registerSuperAdmin();

            getQuotas(memberId, gisu.getId(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.chapters").isArray())
                .andExpect(jsonPath("$.result.chapters[0].chapterId").value(chapter.getId()))
                .andExpect(jsonPath("$.result.editableSchoolIds").isArray())
                .andExpect(jsonPath("$.result.autoAssignableChapterIds[0]").value(chapter.getId()));
        }

        @Test
        @DisplayName("중앙 총괄은 전체 지부 TO를 편집 가능으로 조회한다")
        void centralLeadGetsEditableQuotas() throws Exception {
            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.중앙운영사무국_총괄(challengerId, gisu.getId());
            recruitingSeasonFixture.TO설정(gisu.getId(), school.getId(), 2, 2, 5, 5);

            getQuotas(memberId, gisu.getId(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.revision").isNotEmpty())
                .andExpect(jsonPath("$.result.editableSchoolIds[0]").value(school.getId()))
                .andExpect(jsonPath("$.result.chapters[0].schools[0].isSet").value(true))
                .andExpect(jsonPath("$.result.chapters[0].schools[0].plan").value(2));
        }

        @Test
        @DisplayName("중앙 운영진(HQ_ADMIN)은 editableSchoolIds가 비어있다")
        void centralMemberHasNoEditableSchools() throws Exception {
            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.중앙운영사무국_일반_운영진(challengerId, gisu.getId());

            getQuotas(memberId, gisu.getId(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.editableSchoolIds").isEmpty())
                .andExpect(jsonPath("$.result.autoAssignableChapterIds").isEmpty())
                .andExpect(jsonPath("$.result.chapters").isArray());
        }

        @Test
        @DisplayName("지부장은 본인 지부를 autoAssignable로, 전체 지부 목록을 조회한다")
        void chapterLeadGetsAllChaptersWithOwnEditable() throws Exception {
            Chapter otherChapter = chapterFixture.지부(gisu);
            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.지부장(challengerId, chapter.getId(), gisu.getId());

            getQuotas(memberId, gisu.getId(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.chapters.length()").value(2))
                .andExpect(jsonPath("$.result.autoAssignableChapterIds[0]").value(chapter.getId()))
                .andExpect(jsonPath("$.result.editableSchoolIds[0]").value(school.getId()));
        }

        @Test
        @DisplayName("교내 회장은 본인 지부 데이터만 조회된다")
        void schoolPresidentSeesOnlyOwnChapter() throws Exception {
            chapterFixture.지부(gisu); // 타 지부
            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.학교_회장(challengerId, school.getId(), gisu.getId());

            getQuotas(memberId, gisu.getId(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.chapters.length()").value(1))
                .andExpect(jsonPath("$.result.chapters[0].chapterId").value(chapter.getId()))
                .andExpect(jsonPath("$.result.editableSchoolIds[0]").value(school.getId()))
                .andExpect(jsonPath("$.result.autoAssignableChapterIds").isEmpty());
        }

        @Test
        @DisplayName("chapterId 파라미터로 특정 지부만 필터링할 수 있다")
        void filterByChapterId() throws Exception {
            Chapter other = chapterFixture.지부(gisu);
            Long memberId = registerSuperAdmin();

            getQuotas(memberId, gisu.getId(), chapter.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.chapters.length()").value(1))
                .andExpect(jsonPath("$.result.chapters[0].chapterId").value(chapter.getId()));
        }

        @Test
        @DisplayName("해당 기수 역할이 없는 사용자는 403을 받는다")
        void noRoleReturns403() throws Exception {
            Long memberId = memberFixture.일반().getId();

            getQuotas(memberId, gisu.getId(), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTHORIZATION-0002"));
        }

        @Test
        @DisplayName("로그인하지 않으면 401을 받는다")
        void anonymousReturns401() throws Exception {
            mockMvc.perform(get(QUOTA_PATH, gisu.getId()))
                .andExpect(status().isUnauthorized());
        }
    }

    // =========================================================================
    // PATCH /quotas
    // =========================================================================

    @Nested
    @DisplayName("PATCH 기수 TO 일괄 저장")
    class SaveQuotas {

        @Test
        @DisplayName("중앙 총괄은 TO 없는 첫 저장 시 revision null로 성공한다")
        void centralLeadSavesFirstTime() throws Exception {
            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.중앙운영사무국_총괄(challengerId, gisu.getId());

            String body = """
                {
                  "revision": null,
                  "schools": [{"schoolId": %d, "plan": 2, "design": 2, "webPe": 5, "mobilePe": 5}]
                }
                """.formatted(school.getId());

            patchQuotas(memberId, gisu.getId(), body)
                .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("저장 후 GET으로 조회하면 저장된 TO 값이 반환된다")
        void savedQuotaIsReturnedOnGet() throws Exception {
            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.중앙운영사무국_총괄(challengerId, gisu.getId());

            String body = """
                {
                  "revision": null,
                  "schools": [{"schoolId": %d, "plan": 3, "design": 3, "webPe": 7, "mobilePe": 8}]
                }
                """.formatted(school.getId());

            patchQuotas(memberId, gisu.getId(), body).andExpect(status().isNoContent());

            getQuotas(memberId, gisu.getId(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.chapters[0].schools[0].plan").value(3))
                .andExpect(jsonPath("$.result.chapters[0].schools[0].design").value(3))
                .andExpect(jsonPath("$.result.chapters[0].schools[0].webPe").value(7))
                .andExpect(jsonPath("$.result.chapters[0].schools[0].mobilePe").value(8))
                .andExpect(jsonPath("$.result.chapters[0].schools[0].isSet").value(true));
        }

        @Test
        @DisplayName("교내 회장은 본인 학교 TO를 저장할 수 있다")
        void schoolPresidentSavesOwnSchool() throws Exception {
            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.학교_회장(challengerId, school.getId(), gisu.getId());

            String body = """
                {
                  "revision": null,
                  "schools": [{"schoolId": %d, "plan": 1, "design": 1, "webPe": 2, "mobilePe": 3}]
                }
                """.formatted(school.getId());

            patchQuotas(memberId, gisu.getId(), body)
                .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("교내 회장이 타 학교 TO를 저장하면 403을 받는다")
        void schoolPresidentCannotSaveOtherSchool() throws Exception {
            School other = schoolFixture.지부에_소속된_학교(chapter);
            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.학교_회장(challengerId, school.getId(), gisu.getId());

            String body = """
                {
                  "revision": null,
                  "schools": [{"schoolId": %d, "plan": 1, "design": 1, "webPe": 2, "mobilePe": 3}]
                }
                """.formatted(other.getId());

            patchQuotas(memberId, gisu.getId(), body)
                .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("revision 불일치 시 409를 받는다")
        void revisionConflictReturns409() throws Exception {
            recruitingSeasonFixture.TO설정(gisu.getId(), school.getId(), 2, 2, 5, 5);

            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.중앙운영사무국_총괄(challengerId, gisu.getId());

            String body = """
                {
                  "revision": "2000-01-01T00:00:00Z",
                  "schools": [{"schoolId": %d, "plan": 1, "design": 1, "webPe": 2, "mobilePe": 3}]
                }
                """.formatted(school.getId());

            patchQuotas(memberId, gisu.getId(), body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RECRUITING-0122"));
        }

        @Test
        @DisplayName("해당 기수 역할이 없는 사용자는 403을 받는다")
        void noRoleReturns403() throws Exception {
            Long memberId = memberFixture.일반().getId();

            String body = """
                {
                  "revision": null,
                  "schools": [{"schoolId": %d, "plan": 1, "design": 1, "webPe": 2, "mobilePe": 3}]
                }
                """.formatted(school.getId());

            patchQuotas(memberId, gisu.getId(), body)
                .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("같은 revision으로 동시에 저장하면 한 건만 성공하고 다른 한 건은 409를 받는다")
        void concurrentSaveWithSameRevisionOnlyOneSucceeds() throws Exception {
            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.중앙운영사무국_총괄(challengerId, gisu.getId());
            recruitingSeasonFixture.TO설정(gisu.getId(), school.getId(), 2, 2, 5, 5);

            String revision = extractRevision(
                getQuotas(memberId, gisu.getId(), null)
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()
            );

            String body = """
                {
                  "revision": "%s",
                  "schools": [{"schoolId": %d, "plan": 3, "design": 3, "webPe": 7, "mobilePe": 7}]
                }
                """.formatted(revision, school.getId());

            mockToken(memberId);

            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(2);
            int[] statuses = new int[2];

            ExecutorService executor = Executors.newFixedThreadPool(2);
            for (int i = 0; i < 2; i++) {
                final int idx = i;
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        statuses[idx] = mockMvc.perform(
                            patch(QUOTA_PATH, gisu.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                        ).andReturn().getResponse().getStatus();
                    } catch (Exception e) {
                        statuses[idx] = 500;
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            startLatch.countDown();
            assertThat(doneLatch.await(10, TimeUnit.SECONDS)).isTrue();
            executor.shutdown();

            long successCount = Arrays.stream(statuses).filter(s -> s == 204).count();
            long conflictCount = Arrays.stream(statuses).filter(s -> s == 409).count();

            assertThat(successCount).isEqualTo(1);
            assertThat(conflictCount).isEqualTo(1);
        }
    }

    // =========================================================================
    // POST /quota-previews
    // =========================================================================

    @Nested
    @DisplayName("POST 자동 배정안 계산")
    class ComputeQuotaPreviews {

        @Test
        @DisplayName("중앙 총괄은 전체 지부 자동 배정안을 계산할 수 있다")
        void centralLeadGetsPreview() throws Exception {
            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.중앙운영사무국_총괄(challengerId, gisu.getId());

            postPreview(memberId, gisu.getId(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.chapters").isArray())
                .andExpect(jsonPath("$.result.chapters[0].chapterId").value(chapter.getId()));
        }

        @Test
        @DisplayName("교내 회장은 본인 지부 자동 배정안만 조회된다")
        void schoolPresidentSeesOnlyOwnChapter() throws Exception {
            chapterFixture.지부(gisu); // 타 지부
            Long memberId = memberFixture.학교_소속_일반(school.getId()).getId();
            Long challengerId = challengerFixture.수강_없는_소속(memberId, gisu.getId()).getId();
            challengerRoleFixture.학교_회장(challengerId, school.getId(), gisu.getId());

            postPreview(memberId, gisu.getId(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.chapters.length()").value(1))
                .andExpect(jsonPath("$.result.chapters[0].chapterId").value(chapter.getId()));
        }

        @Test
        @DisplayName("해당 기수 역할이 없는 사용자는 403을 받는다")
        void noRoleReturns403() throws Exception {
            Long memberId = memberFixture.일반().getId();

            postPreview(memberId, gisu.getId(), null)
                .andExpect(status().isForbidden());
        }
    }

    // =========================================================================
    // helpers
    // =========================================================================

    private Long registerSuperAdmin() {
        Long memberId = memberFixture.일반().getId();
        memberFixture.시스템_역할_부여(memberId, MemberSystemRoleType.SUPER_ADMIN);
        return memberId;
    }

    private ResultActions getQuotas(Long memberId, Long gisuId, Long chapterId) throws Exception {
        mockToken(memberId);
        var request = get(QUOTA_PATH, gisuId).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);
        if (chapterId != null) {
            request = request.param("chapterId", chapterId.toString());
        }
        return mockMvc.perform(request);
    }

    private ResultActions patchQuotas(Long memberId, Long gisuId, String body) throws Exception {
        mockToken(memberId);
        return mockMvc.perform(
            patch(QUOTA_PATH, gisuId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
        );
    }

    private ResultActions postPreview(Long memberId, Long gisuId, Long chapterId) throws Exception {
        mockToken(memberId);
        String body = chapterId != null
            ? "{\"chapterId\": " + chapterId + "}"
            : "{}";
        return mockMvc.perform(
            post(PREVIEW_PATH, gisuId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
        );
    }

    private void mockToken(Long memberId) {
        usedMemberIds.add(memberId);
        evictAuthoritySnapshotCacheUseCase.evictByMemberId(memberId);
        given(jwtTokenProvider.validateAccessToken(TOKEN)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(memberId);
        given(jwtTokenProvider.getRolesFromAccessToken(TOKEN)).willReturn(List.of());
    }

    private String extractRevision(String responseBody) throws Exception {
        return objectMapper.readTree(responseBody).at("/result/revision").asText();
    }
}
