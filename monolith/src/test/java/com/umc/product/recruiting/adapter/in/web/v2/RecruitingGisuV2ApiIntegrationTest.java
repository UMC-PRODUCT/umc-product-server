package com.umc.product.recruiting.adapter.in.web.v2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.maintenance.application.port.in.command.RefreshMaintenanceStateUseCase;
import com.umc.product.member.domain.MemberSystemRoleType;
import com.umc.product.organization.application.port.in.command.ManageGisuUseCase;
import com.umc.product.organization.application.port.out.command.SaveGisuPort;
import com.umc.product.organization.domain.Gisu;
import com.umc.product.recruiting.application.port.out.RecruitingActivityPartPort;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.ChallengerFixture;
import com.umc.product.support.fixture.ChallengerRoleFixture;
import com.umc.product.support.fixture.GisuFixture;
import com.umc.product.support.fixture.MemberFixture;
import com.umc.product.support.fixture.RecruitingSeasonFixture;
import com.umc.product.support.fixture.SchoolFixture;

@DisplayName("리크루팅 V2 관리자 기수 상세 조회")
class RecruitingGisuV2ApiIntegrationTest extends IntegrationTestSupport {

    private static final String LIST_PATH = "/api/v2/recruiting/admin/gisus";
    private static final String PATH = LIST_PATH + "/{gisuId}";
    private static final String TOKEN = "recruiting-gisu-token";

    @Autowired
    private GisuFixture gisuFixture;
    @Autowired
    private MemberFixture memberFixture;
    @Autowired
    private ChallengerFixture challengerFixture;
    @Autowired
    private ChallengerRoleFixture challengerRoleFixture;
    @Autowired
    private RefreshMaintenanceStateUseCase refreshMaintenanceStateUseCase;

    @Autowired
    private ObjectMapper mapper;

    @MockitoSpyBean
    private ManageGisuUseCase manageGisu;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private SaveGisuPort saveGisu;

    @Autowired
    private RecruitingSeasonFixture seasonFixture;
    @Autowired
    private SchoolFixture schoolFixture;
    @MockitoSpyBean
    private Clock clock;

    @Autowired
    private RecruitingActivityPartPort activityParts;

    private Gisu gisu;

    @BeforeEach
    void setUp() {
        refreshMaintenanceStateUseCase.refresh();
        gisu = saveGisu.save(Gisu.create(1622L, Instant.parse("2024-01-01T00:00:00Z"),
            Instant.parse("2026-12-31T14:59:00Z"), false));
        doReturn(Instant.parse("2026-12-01T00:00:00Z")).when(clock).instant();
    }

    @Test
    @DisplayName("활동 종료 시각 직전까지 삭제할 수 있다")
    void 활동_종료_직전의_삭제를_허용한다() throws Exception {
        doReturn(gisu.getEndAt().minusNanos(1)).when(clock).instant();
        authenticate(registerSuperAdmin());

        mockMvc.perform(get(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canDelete").value(true));
        mockMvc.perform(delete(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("활동 종료 시각부터 모집 시즌 유무에 관계없이 삭제를 거부한다")
    void 활동_종료_시각에_삭제를_거부한다(boolean hasSeason) throws Exception {
        if (hasSeason) {
            seasonFixture.리크루팅_시즌(gisu.getId(), schoolFixture.학교().getId());
        }
        doReturn(gisu.getEndAt()).when(clock).instant();
        authenticate(registerSuperAdmin());

        mockMvc.perform(get(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canDelete").value(false));
        mockMvc.perform(delete(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ORGANIZATION-0106"));
    }

    @Test
    @DisplayName("기수와 활동 파트를 함께 등록한 뒤 상세에서 같은 순서로 조회한다")
    void 기수와_활동_파트를_함께_등록한다() throws Exception {
        authenticate(registerSuperAdmin());
        var created = mockMvc.perform(post(LIST_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"generation":1634,"recruitingStartAt":"2026-12-10T00:00:00Z","recruitingEndAt":"2026-12-20T00:00:00Z",
                     "startAt":"2027-01-01T00:00:00Z","endAt":"2027-04-01T00:00:00Z",
                     "parts":[{"name":" PM "},{"name":"Design"}]}
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.result.parts[0].name").value("PM"))
            .andExpect(jsonPath("$.result.parts[1].name").value("Design"))
            .andReturn();
        var result = mapper.readTree(created.getResponse().getContentAsString()).path("result");
        mockMvc.perform(get(PATH, result.path("gisuId").asLong()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.parts[0].partId").value(result.path("parts").get(0).path("partId").asText()))
            .andExpect(jsonPath("$.result.parts[1].name").value("Design"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "[{\"name\":\"\"}]",
        "[{\"name\":\"   \"}]",
        "[{\"name\":\"PM\"},{\"name\":\" PM \"}]"
    })
    @DisplayName("빈 이름과 정리 후 중복된 파트 이름은 같은 오류 코드로 거부한다")
    void 유효하지_않은_활동_파트_이름을_거부한다(String parts) throws Exception {
        authenticate(registerSuperAdmin());

        mockMvc.perform(post(LIST_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"generation":1634,"recruitingStartAt":"2026-12-10T00:00:00Z","recruitingEndAt":"2026-12-20T00:00:00Z",
                     "startAt":"2027-01-01T00:00:00Z","endAt":"2027-04-01T00:00:00Z",
                     "parts":%s}
                    """.formatted(parts)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("RECRUITING-0600"));
    }

    @Test
    @DisplayName("활성 기수에서 파트 이름을 수정해도 같은 ID로 커리큘럼을 조회할 수 있다")
    void renamesActiveGisuPartAndKeepsCurriculum() throws Exception {
        // given
        manageGisu.updateActiveGisu(gisu.getId());
        activityParts.saveAll(gisu.getId(), List.of("Web"));
        Long partId = activityParts.listByGisuId(gisu.getId()).getFirst().partId();
        Long memberId = memberFixture.일반("active-gisu-part-editor").getId();
        Long roleId = challengerRoleFixture.중앙운영사무국_총괄(
            registerChallenger(memberId, gisu), gisu.getId()).getId();
        String curriculumPath = PATH + "/activity-parts/{partId}/curriculums";
        authenticate(memberId);

        mockMvc.perform(put(curriculumPath, gisu.getId(), partId).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", roleId.toString()).contentType(MediaType.APPLICATION_JSON).content("""
                    {"revision":"0","curriculums":[{"title":"주니어","workbooks":[]}]}
                    """))
            .andExpect(status().isOk());

        // when
        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", roleId.toString()).contentType(MediaType.APPLICATION_JSON).content("""
                    {"parts":[{"partId":%d,"name":"  Web PE  "}]}
                    """.formatted(partId)))
            .andExpect(status().isOk());

        // then
        getAsMember(memberId, gisu.getId(), roleId).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.active").value(true))
            .andExpect(jsonPath("$.result.canEdit").value(false))
            .andExpect(jsonPath("$.result.canEditParts").value(true))
            .andExpect(jsonPath("$.result.parts[0].partId").value(partId.toString()))
            .andExpect(jsonPath("$.result.parts[0].name").value("Web PE"));
        mockMvc.perform(get(curriculumPath, gisu.getId(), partId).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", roleId.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.partName").value("Web PE"))
            .andExpect(jsonPath("$.result.curriculums[0].title").value("주니어"));

        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", roleId.toString()).contentType(MediaType.APPLICATION_JSON).content("""
                    {"generation":1625,"parts":[{"partId":%d,"name":"다른 이름"}]}
                    """.formatted(partId)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ORGANIZATION-0101"));
        getAsMember(memberId, gisu.getId(), roleId)
            .andExpect(jsonPath("$.result.parts[0].name").value("Web PE"));
    }

    @Test
    @DisplayName("활성화가 모집 기간 수정의 커밋을 기다린 뒤 새 기간을 유지한다")
    void 활성화가_모집_기간_수정을_덮어쓰지_않는다() throws Exception {
        Long id = gisu.getId();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var activation = new TransactionTemplate(transactionManager).execute(transaction -> {
                jdbcTemplate.update("""
                    UPDATE gisu SET recruiting_start_at = '2023-12-01 00:00:00+00',
                        recruiting_end_at = '2023-12-20 00:00:00+00' WHERE id = ?
                    """, id);
                var pending = executor.submit(() -> manageGisu.updateActiveGisu(id));
                await().pollInSameThread().atMost(10, TimeUnit.SECONDS).until(() ->
                    Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                        SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                        WHERE pg_backend_pid() = ANY(pg_blocking_pids(pid)))
                        """, Boolean.class)));
                return pending;
            });
            activation.get(10, TimeUnit.SECONDS);
        }

        assertThat(jdbcTemplate.queryForObject("""
            SELECT is_active AND recruiting_start_at = '2023-12-01 00:00:00+00'
                AND recruiting_end_at = '2023-12-20 00:00:00+00' FROM gisu WHERE id = ?
            """, Boolean.class, id)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"직책 회수", "파트 수정", "학교 등록", "학교 수정", "참여 해제", "지부 배정", "초안 저장", "게시"})
    @DisplayName("기수 활성화 또는 직책 회수가 먼저 완료되면 대기하던 초기 설정 변경을 거부한다")
    void 활성화_후_초기화_권한을_다시_확인한다(String operation) throws Exception {
        // given
        Long memberId = memberFixture.일반("concurrent-gisu-initializer").getId();
        Long roleId = challengerRoleFixture.중앙운영사무국_총괄(
            registerChallenger(memberId, gisu), gisu.getId()).getId();
        var created = createAsMember(memberId, roleId).andExpect(status().isCreated()).andReturn();
        long targetId = mapper.readTree(created.getResponse().getContentAsString())
            .path("result").path("gisuId").asLong();
        activityParts.saveAll(targetId, List.of("PM"));
        long partId = activityParts.listByGisuId(targetId).getFirst().partId();
        String base = LIST_PATH + "/" + targetId;
        String curriculum = base + "/activity-parts/" + partId + "/curriculums";
        String chapter = base + "/chapter-assignments";
        String schools = base + "/schools";
        Long schoolId = schoolFixture.학교().getId();
        String school = schools + "/" + schoolId;
        String registration = "{\"schoolId\":" + schoolId + "}";
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        headers.setContentType(MediaType.APPLICATION_JSON);
        String role = roleId.toString();
        if (operation.equals("학교 수정") || operation.equals("참여 해제")) {
            mockMvc.perform(post(schools).headers(headers).param("challengerRoleId", role).content(registration))
                .andExpect(status().isCreated());
        }
        var request = switch (operation) {
            case "직책 회수", "학교 등록" -> post(schools).content(registration);
            case "학교 수정" -> patch(school).content("{\"shortName\":\"변경\"}");
            case "참여 해제" -> delete(school);
            case "지부 배정" -> put(chapter).content("""
                {"revision":"0","chapters":[{"temporaryKey":"new","name":"새 지부","schoolIds":[]}],"deletedChapterIds":[]}
                """);
            case "초안 저장" -> put(curriculum).content("{\"revision\":\"0\",\"curriculums\":[]}");
            case "게시" -> post(curriculum + "/publish").content("{\"revision\":\"0\"}");
            case "파트 수정" -> patch(base).content("""
                {"parts":[{"partId":%d,"name":"Design"}]}
                """.formatted(partId));
            default -> throw new IllegalArgumentException(operation);
        };
        CountDownLatch reachedLock = new CountDownLatch(1);
        doAnswer(invocation -> {
            reachedLock.countDown();
            return invocation.callRealMethod();
        }).when(manageGisu).lockForSettingsUpdate(targetId, false);

        // when
        try (var executor = Executors.newSingleThreadExecutor()) {
            var activation = new TransactionTemplate(transactionManager);
            var change = activation.execute(transaction -> {
                if (operation.equals("직책 회수")) {
                    jdbcTemplate.queryForObject("SELECT id FROM gisu WHERE id = ? FOR UPDATE", Long.class, targetId);
                    jdbcTemplate.update("DELETE FROM challenger_role WHERE id = ?", roleId);
                } else {
                    jdbcTemplate.update("UPDATE gisu SET is_active = false WHERE is_active");
                    jdbcTemplate.update("UPDATE gisu SET is_active = true WHERE id = ?", targetId);
                }
                var pending = executor.submit(() -> mockMvc.perform(request.headers(headers)
                    .param("challengerRoleId", role)));
                try {
                    assertThat(reachedLock.await(10, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                return pending;
            });

            // then
            change.get(10, TimeUnit.SECONDS).andExpect(status().isForbidden());
        }
        assertThat(activityParts.listByGisuId(targetId).getFirst().name()).isEqualTo("PM");
    }

    @Test
    @DisplayName("기존 파트를 수정하면서 새 파트는 요청 순서로 뒤에 추가한다")
    void 기존_파트와_신규_파트를_함께_저장한다() throws Exception {
        authenticate(registerSuperAdmin());
        activityParts.saveAll(gisu.getId(), List.of("PM", "Web"));
        var existing = activityParts.listByGisuId(gisu.getId());

        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"parts":[{"name":" Web "},{"partId":%d,"name":"Web PE"},{"name":"Design"}]}
                    """.formatted(existing.getLast().partId())))
            .andExpect(status().isOk());
        mockMvc.perform(get(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(jsonPath("$.result.parts[0].name").value("PM"))
            .andExpect(jsonPath("$.result.parts[1].partId").value(existing.getLast().partId().toString()))
            .andExpect(jsonPath("$.result.parts[1].name").value("Web PE"))
            .andExpect(jsonPath("$.result.parts[2].name").value("Web"))
            .andExpect(jsonPath("$.result.parts[3].name").value("Design"));
    }

    @Test
    @DisplayName("기존 이름과 중복된 신규 파트를 거부한다")
    void 중복된_파트_추가를_거부한다() throws Exception {
        authenticate(registerSuperAdmin());
        activityParts.saveAll(gisu.getId(), List.of("PM"));
        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"parts":[{"name":" PM "}]}
                    """))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("RECRUITING-0600"));
    }

    @Test
    @DisplayName("활동 파트 이름을 맞바꿔도 ID와 등록 순서를 유지한다")
    void swapsActivityPartNamesInRegistrationOrder() throws Exception {
        Long adminId = registerSuperAdmin();
        authenticate(adminId);
        activityParts.saveAll(gisu.getId(), List.of("PM", "Design"));
        var parts = activityParts.listByGisuId(gisu.getId());

        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"parts":[{"partId":%d,"name":"PM"},{"partId":%d,"name":"Design"}]}
                    """.formatted(parts.getLast().partId(), parts.getFirst().partId())))
            .andExpect(status().isOk());

        getAsMember(adminId, gisu.getId()).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.parts[0].partId").value(parts.getFirst().partId().toString()))
            .andExpect(jsonPath("$.result.parts[0].name").value("Design"))
            .andExpect(jsonPath("$.result.parts[1].partId").value(parts.getLast().partId().toString()))
            .andExpect(jsonPath("$.result.parts[1].name").value("PM"));
    }

    @Test
    @DisplayName("다른 기수의 파트 변경을 거부하고 함께 요청한 기수 정보 수정도 되돌린다")
    void rejectsForeignActivityPartAndRollsBackGisuUpdate() throws Exception {
        Long adminId = registerSuperAdmin();
        authenticate(adminId);
        Long otherGisuId = gisuFixture.비활성_기수(1623L).getId();
        activityParts.saveAll(otherGisuId, List.of("PM"));
        Long foreignId = activityParts.listByGisuId(otherGisuId).getFirst().partId();

        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"generation":1625,"parts":[{"partId":%d,"name":"Design"}]}
                    """.formatted(foreignId)))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("RECRUITING-0601"));

        getAsMember(adminId, gisu.getId()).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.generation").value(1622));
        getAsMember(adminId, otherGisuId).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.parts[0].name").value("PM"));
    }

    @ParameterizedTest
    @ValueSource(strings = {" Design ", "   ", "PM\\u0000Design"})
    @DisplayName("변경하지 않는 파트와 이름이 겹치거나 새 이름이 비어 있으면 거부한다")
    void rejectsInvalidActivityPartRename(String name) throws Exception {
        Long adminId = registerSuperAdmin();
        authenticate(adminId);
        activityParts.saveAll(gisu.getId(), List.of("PM", "Design"));
        Long partId = activityParts.listByGisuId(gisu.getId()).getFirst().partId();

        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"parts":[{"partId":%d,"name":"%s"}]}
                    """.formatted(partId, name)))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("RECRUITING-0600"));

        getAsMember(adminId, gisu.getId()).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.parts[0].name").value("PM"));
    }

    @Test
    @DisplayName("파트 ID가 잘못됐거나 같은 파트를 두 번 수정하면 거부한다")
    void rejectsInvalidOrDuplicateActivityPartId() throws Exception {
        authenticate(registerSuperAdmin());
        activityParts.saveAll(gisu.getId(), List.of("PM"));
        Long partId = activityParts.listByGisuId(gisu.getId()).getFirst().partId();

        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"parts":[{"partId":0,"name":"Design"}]}
                    """))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON-400"));
        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"parts":[{"partId":%d,"name":"Design"},{"partId":%d,"name":"Web"}]}
                    """.formatted(partId, partId)))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("RECRUITING-0600"));
    }

    @Test
    @DisplayName("대상 기수 중앙 운영국원은 기수 정보를 조회할 수 있다")
    void centralStaffCanReadGisu() throws Exception {
        // given
        Long memberId = memberFixture.일반("gisu-staff").getId();
        Long challengerId = registerChallenger(memberId, gisu);
        var role = challengerRoleFixture.중앙운영사무국_일반_운영진(challengerId, gisu.getId());

        // when & then
        getAsMember(memberId, gisu.getId(), role.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.gisuId").value(gisu.getId()))
            .andExpect(jsonPath("$.result.generation").value(gisu.getGeneration()))
            .andExpect(jsonPath("$.result.startAt").value(gisu.getStartAt().toString()))
            .andExpect(jsonPath("$.result.endAt").value(gisu.getEndAt().toString()))
            .andExpect(jsonPath("$.result.active").value(false))
            .andExpect(jsonPath("$.result.canEdit").value(false))
            .andExpect(jsonPath("$.result.canDelete").value(false));
    }

    @Test
    @DisplayName("대상 기수 총괄에게는 편집과 삭제 권한을 표시한다")
    void centralLeadCanManageGisu() throws Exception {
        // given
        Long memberId = memberFixture.일반("gisu-lead").getId();
        Long challengerId = registerChallenger(memberId, gisu);
        var role = challengerRoleFixture.중앙운영사무국_총괄(challengerId, gisu.getId());

        // when & then
        getAsMember(memberId, gisu.getId(), role.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canEdit").value(true))
            .andExpect(jsonPath("$.result.canDelete").value(true));
    }

    @Test
    @DisplayName("총괄은 전체 기수 목록과 상세를 조회하고 다른 기수는 수정하거나 삭제할 수 없다")
    void 총괄은_다른_기수를_읽기_전용으로_조회한다() throws Exception {
        // given
        Gisu otherGisu = gisuFixture.비활성_기수(1623L);
        Long memberId = memberFixture.일반("other-gisu-lead").getId();
        Long challengerId = registerChallenger(memberId, otherGisu);
        var role = challengerRoleFixture.중앙운영사무국_총괄(challengerId, otherGisu.getId());
        var schoolRole = challengerRoleFixture.학교_회장(registerChallenger(memberId, gisu), 1L, gisu.getId());

        // when & then
        getAsMember(memberId, gisu.getId(), role.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canEdit").value(false))
            .andExpect(jsonPath("$.result.canDelete").value(false));
        listAsMember(memberId, role.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result[*].generation").value(hasItem(gisu.getGeneration().toString())))
            .andExpect(jsonPath("$.result[*].generation").value(hasItem(otherGisu.getGeneration().toString())));
        listAsMember(memberId, schoolRole.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.length()").value(1))
            .andExpect(jsonPath("$.result[0].gisuId").value(gisu.getId()));
        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", role.getId().toString())
                .contentType(MediaType.APPLICATION_JSON).content("{\"generation\":1625}"))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", role.getId().toString()))
            .andExpect(status().isForbidden());
        getAsMember(memberId, gisu.getId()).andExpect(status().isForbidden());
        Long otherMemberId = memberFixture.일반("other-role-owner").getId();
        getAsMember(otherMemberId, gisu.getId(), role.getId()).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("슈퍼 관리자는 대상 기수 역할 없이 기수 정보와 관리 권한을 조회한다")
    void superAdminCanReadAndManageGisu() throws Exception {
        // given
        Long memberId = registerSuperAdmin();

        // when & then
        getAsMember(memberId, gisu.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.gisuId").value(gisu.getId()))
            .andExpect(jsonPath("$.result.canEdit").value(true))
            .andExpect(jsonPath("$.result.canDelete").value(true));
    }

    @Test
    @DisplayName("조회 권한을 통과해도 기수가 존재하지 않으면 404를 응답한다")
    void missingGisuReturnsNotFound() throws Exception {
        // given
        Long memberId = registerSuperAdmin();

        // when & then
        getAsMember(memberId, Long.MAX_VALUE)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ORGANIZATION-0020"));
    }

    @Test
    @DisplayName("로그인하지 않으면 401을 응답한다")
    void anonymousRequestIsUnauthorized() throws Exception {
        // when & then
        mockMvc.perform(get(PATH, gisu.getId()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("중앙 운영국원이 여러 기수에 직책이 있어도 선택한 직책의 기수만 조회한다")
    void 중앙_운영국원은_선택한_직책의_기수만_조회한다() throws Exception {
        // given
        Gisu otherGisu = gisuFixture.비활성_기수(1623L);
        Long memberId = memberFixture.일반("gisu-list-staff").getId();
        var role = challengerRoleFixture.중앙운영사무국_일반_운영진(registerChallenger(memberId, gisu), gisu.getId());
        challengerRoleFixture.중앙운영사무국_일반_운영진(registerChallenger(memberId, otherGisu), otherGisu.getId());

        // when & then
        listAsMember(memberId, role.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.length()").value(1))
            .andExpect(jsonPath("$.result[0].gisuId").value(gisu.getId()));
    }

    @Test
    @DisplayName("슈퍼 관리자는 직책 ID 없이 전체 기수를 조회한다")
    void 슈퍼_관리자는_직책_ID_없이_전체_기수를_조회한다() throws Exception {
        // given
        Gisu otherGisu = gisuFixture.비활성_기수(1623L);
        Long memberId = registerSuperAdmin();

        // when & then
        listAsMember(memberId, null)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result[*].generation").value(hasItem(gisu.getGeneration().toString())))
            .andExpect(jsonPath("$.result[*].generation").value(hasItem(otherGisu.getGeneration().toString())));
    }

    @Test
    @DisplayName("일반 운영진이 본인의 유효한 직책을 선택하지 않으면 기수 목록 조회를 거부한다")
    void 본인의_유효한_직책이_아니면_기수_목록_조회를_거부한다() throws Exception {
        // given
        Long memberId = memberFixture.일반("gisu-list-owner").getId();
        Long otherMemberId = memberFixture.일반("list-other-owner").getId();
        challengerRoleFixture.중앙운영사무국_총괄(registerChallenger(memberId, gisu), gisu.getId());
        var otherRole = challengerRoleFixture.학교_회장(registerChallenger(otherMemberId, gisu), 1L, gisu.getId());

        // when & then
        listAsMember(memberId, null)
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("AUTHORIZATION-0002"));
        listAsMember(memberId, otherRole.getId()).andExpect(status().isForbidden());
        listAsMember(memberId, Long.MAX_VALUE).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "invalid"})
    @DisplayName("직책 ID 형식이 잘못되면 기수 목록 조회와 생성에서 400을 반환한다")
    void 직책_ID_형식이_잘못되면_목록과_생성에서_400을_반환한다(String challengerRoleId) throws Exception {
        // given
        Long memberId = memberFixture.일반("bad-role-id").getId();
        authenticate(memberId);

        // when & then
        mockMvc.perform(get(LIST_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", challengerRoleId))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("COMMON-400"));
        mockMvc.perform(post(LIST_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", challengerRoleId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"generation":1634,"recruitingStartAt":"2026-12-10T00:00:00Z","recruitingEndAt":"2026-12-20T00:00:00Z",
                     "startAt":"2027-01-01T00:00:00Z","endAt":"2027-04-01T00:00:00Z"}
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("COMMON-400"));
    }

    @Test
    @DisplayName("슈퍼 관리자가 신규 기수를 생성하고 수정한 뒤 삭제할 수 있다")
    void superAdminManagesNewGisu() throws Exception {
        // given
        authenticate(registerSuperAdmin());
        String authorization = "Bearer " + TOKEN;
        String createBody = """
            {"generation":1624,"recruitingStartAt":"2026-12-10T00:00:00Z","recruitingEndAt":"2026-12-20T00:00:00Z",
             "startAt":"2027-01-01T00:00:00Z","endAt":"2027-04-01T00:00:00Z"}
            """;

        // when
        var result = mockMvc.perform(post(LIST_PATH).header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON).content(createBody))
            .andExpect(status().isCreated())
            .andReturn();
        long created = mapper.readTree(result.getResponse().getContentAsString())
            .path("result").path("gisuId").asLong();

        // then
        mockMvc.perform(patch(PATH, created).header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON).content("{\"generation\":1625}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.generation").value(1625));
        mockMvc.perform(delete(PATH, created).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("학교 운영진은 자기 기수에 들어갈 수 있고 기수 수정은 할 수 없다")
    void schoolStaffCanReadOwnGisu() throws Exception {
        Long memberId = memberFixture.일반("gisu-school-staff").getId();
        var role = challengerRoleFixture.학교_회장(registerChallenger(memberId, gisu), 1L, gisu.getId());

        getAsMember(memberId, gisu.getId(), role.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canEdit").value(false))
            .andExpect(jsonPath("$.result.canEditParts").value(false));
        listAsMember(memberId, role.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result[0].gisuId").value(gisu.getId()));
        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", role.getId().toString())
                .contentType(MediaType.APPLICATION_JSON).content("{\"generation\":1625}"))
            .andExpect(status().isForbidden());

        activityParts.saveAll(gisu.getId(), List.of("PM"));
        Long partId = activityParts.listByGisuId(gisu.getId()).getFirst().partId();
        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", role.getId().toString())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"parts":[{"partId":%d,"name":"Design"}]}
                    """.formatted(partId)))
            .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("기존 기수 중앙 총괄은 신규 기수를 생성할 수 있다")
    void centralPresidentCanCreateGisu() throws Exception {
        // given
        Long memberId = memberFixture.일반("gisu-create-president").getId();
        Long challengerId = registerChallenger(memberId, gisu);
        var creatorRole = challengerRoleFixture.중앙운영사무국_총괄(challengerId, gisu.getId());

        // when & then
        var created = createAsMember(memberId, creatorRole.getId())
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.result.generation").value(1634))
            .andReturn();
        Long createdId = mapper.readTree(created.getResponse().getContentAsString())
            .path("result").path("gisuId").asLong();
        getAsMember(memberId, createdId, creatorRole.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canEdit").value(true));
        Long otherCoreId = memberFixture.일반("gisu-other-core").getId();
        var otherRole = challengerRoleFixture.중앙운영사무국_부총괄(registerChallenger(otherCoreId, gisu), gisu.getId());
        getAsMember(otherCoreId, createdId, otherRole.getId()).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canEdit").value(false));

        manageGisu.updateActiveGisu(createdId);
        manageGisu.updateActiveGisu(gisu.getId());
        getAsMember(memberId, createdId, creatorRole.getId()).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canEdit").value(false))
            .andExpect(jsonPath("$.result.canDelete").value(false));
    }

    @Test
    @DisplayName("기존 기수 중앙 부총괄은 신규 기수를 생성할 수 있다")
    void centralVicePresidentCanCreateGisu() throws Exception {
        // given
        Long memberId = memberFixture.일반("gisu-create-vice-president").getId();
        Long challengerId = registerChallenger(memberId, gisu);
        var role = challengerRoleFixture.중앙운영사무국_부총괄(challengerId, gisu.getId());

        // when & then
        createAsMember(memberId, role.getId())
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.result.generation").value(1634));
    }

    @Test
    @DisplayName("중앙 운영국원은 신규 기수를 생성할 수 없다")
    void centralStaffCannotCreateGisu() throws Exception {
        // given
        Long memberId = memberFixture.일반("gisu-create-staff").getId();
        Long challengerId = registerChallenger(memberId, gisu);
        var role = challengerRoleFixture.중앙운영사무국_일반_운영진(challengerId, gisu.getId());

        // when & then
        authenticate(memberId);
        mockMvc.perform(get(LIST_PATH + "/creation-eligibility").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", role.getId().toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canCreate").value(false))
            .andExpect(jsonPath("$.result.creatableAt").doesNotExist());
        createAsMember(memberId, role.getId())
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("AUTHORIZATION-0002"));
    }

    @Test
    @DisplayName("총괄과 학교 회장을 겸임하는 회원은 자신의 총괄 직책을 선택해야 기수를 생성할 수 있다")
    void 겸임_회원은_자신의_총괄_직책을_선택해야_기수를_생성한다() throws Exception {
        // given
        Gisu otherGisu = gisuFixture.비활성_기수(1623L);
        Long memberId = memberFixture.일반("gisu-create-dual-role").getId();
        Long otherMemberId = memberFixture.일반("create-other-core").getId();
        var presidentRole = challengerRoleFixture.중앙운영사무국_총괄(registerChallenger(memberId, gisu), gisu.getId());
        var schoolRole = challengerRoleFixture.학교_회장(registerChallenger(memberId, otherGisu), 1L, otherGisu.getId());
        var otherRole = challengerRoleFixture.중앙운영사무국_부총괄(registerChallenger(otherMemberId, gisu), gisu.getId());

        // when & then
        authenticate(memberId);
        String eligibility = LIST_PATH + "/creation-eligibility";
        mockMvc.perform(get(eligibility).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", schoolRole.getId().toString()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.canCreate").value(false));
        mockMvc.perform(get(eligibility).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", presidentRole.getId().toString()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.canCreate").value(true));
        mockMvc.perform(get(eligibility).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", otherRole.getId().toString()))
            .andExpect(status().isForbidden());
        mockMvc.perform(get(eligibility).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", "0"))
            .andExpect(status().isBadRequest());
        createAsMember(memberId, schoolRole.getId())
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("AUTHORIZATION-0002"));
        createAsMember(memberId, otherRole.getId()).andExpect(status().isForbidden());
        createAsMember(memberId, Long.MAX_VALUE).andExpect(status().isForbidden());
        createAsMember(memberId, null).andExpect(status().isForbidden());
        createAsMember(memberId, presidentRole.getId()).andExpect(status().isCreated());
    }

    private ResultActions listAsMember(Long memberId, Long challengerRoleId) throws Exception {
        authenticate(memberId);
        var request = get(LIST_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);
        if (challengerRoleId != null) {
            request.param("challengerRoleId", challengerRoleId.toString());
        }
        return mockMvc.perform(request);
    }

    private ResultActions createAsMember(Long memberId, Long challengerRoleId) throws Exception {
        authenticate(memberId);
        var request = post(LIST_PATH)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"generation":1634,"recruitingStartAt":"2026-12-10T00:00:00Z","recruitingEndAt":"2026-12-20T00:00:00Z",
                 "startAt":"2027-01-01T00:00:00Z","endAt":"2027-04-01T00:00:00Z"}
                """);
        if (challengerRoleId != null) {
            request.param("challengerRoleId", challengerRoleId.toString());
        }
        return mockMvc.perform(request);
    }

    private Long registerChallenger(Long memberId, Gisu targetGisu) {
        return challengerFixture.챌린저(memberId, ChallengerPart.WEB_PRODUCT_ENGINEER, targetGisu.getId()).getId();
    }

    private Long registerSuperAdmin() {
        Long memberId = memberFixture.일반("gisu-super-admin").getId();
        memberFixture.시스템_역할_부여(memberId, MemberSystemRoleType.SUPER_ADMIN);
        return memberId;
    }

    private ResultActions getAsMember(Long memberId, Long gisuId) throws Exception {
        authenticate(memberId);
        return mockMvc.perform(get(PATH, gisuId).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN));
    }

    private ResultActions getAsMember(Long memberId, Long gisuId, Long challengerRoleId) throws Exception {
        authenticate(memberId);
        return mockMvc.perform(get(PATH, gisuId).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
            .param("challengerRoleId", challengerRoleId.toString()));
    }

    @Test
    @DisplayName("공식 모집 25일을 허용하고 시작과 종료 경계에서 편집 범위를 제한한다")
    void 공식_모집_기간_경계에서_수정과_삭제를_제한한다() throws Exception {
        authenticate(registerSuperAdmin());
        Instant start = Instant.parse("2098-02-01T00:00:00Z");
        Instant end = Instant.parse("2098-02-25T14:59:00Z");
        var created = mockMvc.perform(post(LIST_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"generation":1634,"startAt":"2098-03-01T00:00:00Z","endAt":"2098-09-01T00:00:00Z",
                     "recruitingStartAt":"%s","recruitingEndAt":"%s"}
                    """.formatted(start, end)))
            .andExpect(status().isCreated()).andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).path("result").path("gisuId").asLong();

        doReturn(start.minusSeconds(1)).when(clock).instant();
        mockMvc.perform(get(PATH, id).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(jsonPath("$.result.canDelete").value(true));
        doReturn(start).when(clock).instant();
        mockMvc.perform(delete(PATH, id).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORGANIZATION-0111"));
        mockMvc.perform(get(PATH, id).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(jsonPath("$.result.canEditRecruitingStart").value(false))
            .andExpect(jsonPath("$.result.canEdit").value(true));
        mockMvc.perform(patch(PATH, id).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"recruitingStartAt":"2098-02-02T00:00:00Z"}
                    """))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORGANIZATION-0108"));
        mockMvc.perform(get(PATH, id).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(jsonPath("$.result.canDelete").value(false));
        doReturn(end).when(clock).instant();
        mockMvc.perform(get(PATH, id).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(jsonPath("$.result.canEditParts").value(false))
            .andExpect(jsonPath("$.result.canDelete").value(false));
        mockMvc.perform(delete(PATH, id).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORGANIZATION-0111"));
        mockMvc.perform(patch(PATH, id).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORGANIZATION-0109"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2098-02-25T15:00:00Z", "2098-02-01T00:00:00Z"})
    @DisplayName("한국 시간 기준 26일이거나 종료와 시작이 같은 모집 기간은 거부한다")
    void 잘못된_모집_기간을_거부한다(String end) throws Exception {
        authenticate(registerSuperAdmin());
        mockMvc.perform(post(LIST_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"generation":1634,"startAt":"2098-03-01T00:00:00Z","endAt":"2098-09-01T00:00:00Z",
                     "recruitingStartAt":"2098-02-01T00:00:00Z","recruitingEndAt":"%s"}
                    """.formatted(end)))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("ORGANIZATION-0107"));
    }

    @Test
    void 한국_시간으로_최근_기수_활동_종료일_50일_전부터_생성한다() throws Exception {
        Long admin = registerSuperAdmin();
        Instant opens = Instant.parse("2026-11-10T15:00:00Z");
        authenticate(admin);
        doReturn(opens.minusSeconds(1)).when(clock).instant();
        mockMvc.perform(get(LIST_PATH + "/creation-eligibility").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canCreate").value(false))
            .andExpect(jsonPath("$.result.creatableAt").value(opens.toString()));
        createAsMember(admin, null).andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ORGANIZATION-0110"));
        doReturn(opens).when(clock).instant();
        mockMvc.perform(get(LIST_PATH + "/creation-eligibility").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result.canCreate").value(true));
        createAsMember(admin, null).andExpect(status().isCreated());
    }

    @Test
    void 공식_모집_기간_없이_생성할_수_없다() throws Exception {
        authenticate(registerSuperAdmin());
        mockMvc.perform(post(LIST_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"generation":1634,"startAt":"2027-01-01T00:00:00Z","endAt":"2027-04-01T00:00:00Z"}
                    """))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON-400"));
    }

    @Test
    void 잠금_대기_중_모집이_시작되면_총괄의_파트_삭제를_거절한다() throws Exception {
        // given
        long partId = preparePartDeletion();
        Long memberId = memberFixture.일반("period-manager").getId();
        Long roleId = challengerRoleFixture.중앙운영사무국_총괄(
            registerChallenger(memberId, gisu), gisu.getId()).getId();
        authenticate(memberId);
        doAnswer(invocation -> {
            try (var executor = Executors.newSingleThreadExecutor()) {
                executor.submit(() -> jdbcTemplate.update("""
                    UPDATE gisu SET recruiting_start_at = '2026-12-01 00:00:00+00' WHERE id = ?
                    """, gisu.getId())).get(10, TimeUnit.SECONDS);
            }
            return invocation.callRealMethod();
        }).when(manageGisu).lockForSettingsUpdate(gisu.getId(), false);

        // when & then
        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .param("challengerRoleId", roleId.toString()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"deletePartIds":[%d]}
                    """.formatted(partId)))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RECRUITING-0602"));
        assertThat(activityParts.listByGisuId(gisu.getId())).hasSize(2);
    }

    private long preparePartDeletion() throws Exception {
        authenticate(registerSuperAdmin());
        activityParts.saveAll(gisu.getId(), List.of("PM", "Web"));
        mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"startAt":"2026-12-21T00:00:00Z","recruitingStartAt":"2026-12-10T00:00:00Z",
                     "recruitingEndAt":"2026-12-20T00:00:00Z"}
                    """)).andExpect(status().isOk());
        return activityParts.listByGisuId(gisu.getId()).getFirst().partId();
    }

    private ResultActions changeParts(String body) throws Exception {
        return mockMvc.perform(patch(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
            .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void 모집_직전_파트를_삭제하면_초안과_게시본과_예약도_정리한다() throws Exception {
        long id = preparePartDeletion();
        jdbcTemplate.update("""
            INSERT INTO recruiting_activity_part_curriculum_draft (activity_part_id, revision, updated_at, content)
            VALUES (?, '1', now(), '[]')
            """, id);
        jdbcTemplate.update("""
            INSERT INTO recruiting_activity_part_curriculum_publication
                (activity_part_id, revision, snapshot, requested_at, effective_at)
            VALUES (?, '1', '{}', now() - interval '2 days', now() - interval '1 day'),
                   (?, '2', '{}', now(), now() + interval '1 day')
            """, id, id);
        doReturn(Instant.parse("2026-12-09T23:59:59Z")).when(clock).instant();
        mockMvc.perform(get(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(jsonPath("$.result.canDeleteParts").value(true));
        changeParts("""
            {"deletePartIds":[%d],"parts":[{"name":"PM"}]}
            """.formatted(id)).andExpect(status().isOk());

        var remaining = activityParts.listByGisuId(gisu.getId());
        assertThat(remaining).extracting(part -> part.name()).containsExactly("Web", "PM");
        assertThat(remaining.getLast().partId()).isNotEqualTo(id);
        assertThat(jdbcTemplate.queryForObject("""
            SELECT count(*) FROM recruiting_activity_part_curriculum_draft WHERE activity_part_id = ?
            """, Integer.class, id)).isZero();
        assertThat(jdbcTemplate.queryForObject("""
            SELECT count(*) FROM recruiting_activity_part_curriculum_publication WHERE activity_part_id = ?
            """, Integer.class, id)).isZero();
    }

    @Test
    void 모집_시작_정각부터_파트_삭제만_차단한다() throws Exception {
        long id = preparePartDeletion();
        doReturn(Instant.parse("2026-12-10T00:00:00Z")).when(clock).instant();
        mockMvc.perform(get(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(jsonPath("$.result.canDeleteParts").value(false))
            .andExpect(jsonPath("$.result.canEditParts").value(true));
        changeParts("""
            {"deletePartIds":[%d]}
            """.formatted(id)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RECRUITING-0602"));
        assertThat(activityParts.listByGisuId(gisu.getId())).hasSize(2);
    }

    @Test
    void 타_기수와_중복_및_수정_대상_파트를_삭제할_수_없다() throws Exception {
        long id = preparePartDeletion();
        Long other = gisuFixture.비활성_기수(1623L).getId();
        activityParts.saveAll(other, List.of("PM"));
        long foreign = activityParts.listByGisuId(other).getFirst().partId();
        changeParts("""
            {"deletePartIds":[%d,%d]}
            """.formatted(id, foreign)).andExpect(status().isNotFound());
        changeParts("""
            {"deletePartIds":[%d,%d]}
            """.formatted(id, id)).andExpect(status().isBadRequest());
        changeParts("""
            {"deletePartIds":[%d],"parts":[{"partId":%d,"name":"Design"}]}
            """.formatted(id, id)).andExpect(status().isBadRequest());
        assertThat(activityParts.listByGisuId(gisu.getId())).hasSize(2);
        assertThat(activityParts.listByGisuId(other)).hasSize(1);
    }

    @Test
    void 모집_기간_최초_설정과_파트_삭제를_함께_요청하면_초안까지_보존한다() throws Exception {
        authenticate(registerSuperAdmin());
        activityParts.saveAll(gisu.getId(), List.of("PM"));
        Long id = activityParts.listByGisuId(gisu.getId()).getFirst().partId();
        jdbcTemplate.update("""
            INSERT INTO recruiting_activity_part_curriculum_draft (activity_part_id, revision, updated_at, content)
            VALUES (?, '1', now(), '[]')
            """, id);

        changeParts("""
            {"startAt":"2026-12-21T00:00:00Z","recruitingStartAt":"2026-12-10T00:00:00Z",
             "recruitingEndAt":"2026-12-20T00:00:00Z","deletePartIds":[%d]}
            """.formatted(id)).andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RECRUITING-0602"));

        mockMvc.perform(get(PATH, gisu.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
            .andExpect(jsonPath("$.result.recruitingStartAt").doesNotExist())
            .andExpect(jsonPath("$.result.canDeleteParts").value(false));
        assertThat(jdbcTemplate.queryForObject("""
            SELECT count(*) FROM recruiting_activity_part_curriculum_draft WHERE activity_part_id = ?
            """, Integer.class, id)).isOne();
    }

    private void authenticate(Long memberId) {
        given(jwtTokenProvider.validateAccessToken(TOKEN)).willReturn(true);
        given(jwtTokenProvider.parseAccessToken(TOKEN)).willReturn(memberId);
        given(jwtTokenProvider.getRolesFromAccessToken(TOKEN)).willReturn(List.of());
    }
}
