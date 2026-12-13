package com.umc.product.project.application.service.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import com.umc.product.authorization.application.port.in.query.GetChallengerRoleUseCase;
import com.umc.product.challenger.application.port.in.query.GetChallengerUseCase;
import com.umc.product.challenger.application.port.in.query.dto.ChallengerInfo;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.common.domain.enums.ChallengerStatus;
import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.organization.application.port.in.query.GetChapterUseCase;
import com.umc.product.project.application.port.out.LoadProjectApplicationPort;
import com.umc.product.project.application.port.out.LoadProjectMatchingRoundPort;
import com.umc.product.project.application.port.out.LoadProjectMemberPort;
import com.umc.product.project.application.port.out.LoadProjectPartQuotaPort;
import com.umc.product.project.application.port.out.LoadProjectPort;
import com.umc.product.project.application.port.out.LockProjectMatchingPort;
import com.umc.product.project.application.port.out.SaveProjectApplicationPort;
import com.umc.product.project.application.port.out.SaveProjectMemberPort;
import com.umc.product.project.application.port.out.ScheduleRandomMatchingPort;
import com.umc.product.project.application.service.policy.DesignerMatchingPolicy;
import com.umc.product.project.application.service.policy.DeveloperMatchingPolicy;
import com.umc.product.project.application.service.policy.MatchingDecisionPolicy;
import com.umc.product.project.application.service.policy.ProjectMatchingChapterResolver;
import com.umc.product.project.application.service.policy.ProjectMatchingChapterResolver.ChapterTransferDelta;
import com.umc.product.project.domain.Project;
import com.umc.product.project.domain.ProjectApplication;
import com.umc.product.project.domain.ProjectApplicationForm;
import com.umc.product.project.domain.ProjectMatchingRound;
import com.umc.product.project.domain.ProjectMember;
import com.umc.product.project.domain.ProjectPartQuota;
import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;
import com.umc.product.project.domain.enums.ProjectApplicationStatus;
import com.umc.product.project.domain.enums.ProjectMemberStatus;
import com.umc.product.project.domain.enums.ProjectStatus;
import com.umc.product.project.domain.exception.ProjectDomainException;
import com.umc.product.project.domain.exception.ProjectErrorCode;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProjectMatchingRoundFinalizationCommandServiceTest {

    private static final Long ROUND_ID = 1L;
    private static final Long PROJECT_ID = 100L;
    private static final Long GISU_ID = 5L;
    private static final Long EXECUTOR_MEMBER_ID = 999L;

    private static final Instant ROUND_DECISION_DEADLINE = Instant.now().minusSeconds(60);

    @Mock
    LoadProjectMatchingRoundPort loadProjectMatchingRoundPort;
    @Mock
    LoadProjectApplicationPort loadProjectApplicationPort;
    @Mock
    SaveProjectApplicationPort saveProjectApplicationPort;
    @Mock
    LoadProjectPort loadProjectPort;
    @Mock
    LoadProjectPartQuotaPort loadProjectPartQuotaPort;
    @Mock
    LoadProjectMemberPort loadProjectMemberPort;
    @Mock
    SaveProjectMemberPort saveProjectMemberPort;
    @Mock
    GetChallengerRoleUseCase getChallengerRoleUseCase;
    @Mock
    GetChallengerUseCase getChallengerUseCase;
    @Mock
    GetMemberUseCase getMemberUseCase;
    @Mock
    ProjectMatchingChapterResolver matchingChapterResolver;

    @Captor
    ArgumentCaptor<Collection<ProjectMember>> approvedMembersCaptor;

    @Mock
    LockProjectMatchingPort lockProjectMatchingPort;
    @Mock
    ScheduleRandomMatchingPort scheduleRandomMatchingPort;
    @Mock
    GetChapterUseCase getChapterUseCase;

    ProjectMatchingRoundFinalizationCommandService sut;

    @BeforeEach
    void setUp() {
        sut = new ProjectMatchingRoundFinalizationCommandService(
            loadProjectMatchingRoundPort,
            lockProjectMatchingPort,
            loadProjectApplicationPort,
            saveProjectApplicationPort,
            loadProjectPort,
            loadProjectPartQuotaPort,
            loadProjectMemberPort,
            saveProjectMemberPort,
            List.<MatchingDecisionPolicy>of(new DesignerMatchingPolicy(), new DeveloperMatchingPolicy()),
            new Random(42L),
            getChallengerRoleUseCase,
            getChallengerUseCase,
            getMemberUseCase,
            matchingChapterResolver,
            scheduleRandomMatchingPort,
            getChapterUseCase
        );
        lenient().when(matchingChapterResolver.deltaOf(any())).thenReturn(ChapterTransferDelta.empty());
        given(getMemberUseCase.findAllSchoolIdsByIds(any())).willAnswer(invocation -> {
            Set<Long> memberIds = invocation.getArgument(0);
            return memberIds.stream().collect(Collectors.toMap(id -> id, id -> id));
        });
        given(getChapterUseCase.getGisuIdByChapterId(1L)).willReturn(5L);
        given(getChallengerRoleUseCase.isCentralCoreInGisu(EXECUTOR_MEMBER_ID, 5L)).willReturn(true);
    }

    @Nested
    class autoDecide {

        @Test
        void 여러_프로젝트에_지원한_동일인을_한_차수에서_중복_선발하지_않는다() {
            // given
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DEVELOPER);
            Project first = projectWithId(PROJECT_ID);
            Project second = projectWithId(101L);
            ProjectApplication firstApplication = application(101L, 11L, ProjectApplicationStatus.SUBMITTED, first, round);
            ProjectApplication secondApplication = application(102L, 11L, ProjectApplicationStatus.SUBMITTED, second, round);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of(firstApplication, secondApplication));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(11L, challenger(11L, ChallengerPart.WEB_PRODUCT_ENGINEER)));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any())).willReturn(Map.of(
                PROJECT_ID, List.of(partQuota(first, ChallengerPart.WEB_PRODUCT_ENGINEER, 1L)),
                101L, List.of(partQuota(second, ChallengerPart.WEB_PRODUCT_ENGINEER, 1L))));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(approvedMembersCaptor.capture());
            assertThat(approvedMembersCaptor.getValue()).extracting(ProjectMember::getMemberId).containsExactly(11L);
        }

        @Test
        void 다른_프로젝트의_APPROVED_지원자를_먼저_처리하는_프로젝트에서_보충_선발하지_않는다() {
            // given
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DEVELOPER);
            Project first = projectWithId(PROJECT_ID);
            Project second = projectWithId(101L);
            ProjectApplication submitted = application(101L, 11L, ProjectApplicationStatus.SUBMITTED, first, round);
            ProjectApplication approved = application(102L, 11L, ProjectApplicationStatus.APPROVED, second, round);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of(submitted, approved));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(11L, challenger(11L, ChallengerPart.WEB_PRODUCT_ENGINEER)));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any())).willReturn(Map.of(
                PROJECT_ID, List.of(partQuota(first, ChallengerPart.WEB_PRODUCT_ENGINEER, 1L)),
                101L, List.of(partQuota(second, ChallengerPart.WEB_PRODUCT_ENGINEER, 1L))));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(approvedMembersCaptor.capture());
            assertThat(approvedMembersCaptor.getValue()).extracting(ProjectMember::getApplication).containsExactly(approved);
        }

        @Test
        void 동일인의_APPROVED_지원서가_여러_개면_자동_선발을_중단한다() {
            // given
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DEVELOPER);
            Project first = projectWithId(PROJECT_ID);
            Project second = projectWithId(101L);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of(
                application(101L, 11L, ProjectApplicationStatus.APPROVED, first, round),
                application(102L, 11L, ProjectApplicationStatus.APPROVED, second, round)));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(11L, challenger(11L, ChallengerPart.WEB_PRODUCT_ENGINEER)));

            // when & then
            assertThatThrownBy(() -> sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID))
                .isInstanceOf(ProjectDomainException.class).extracting("baseCode")
                .isEqualTo(ProjectErrorCode.PROJECT_MATCHING_DUPLICATE_APPROVAL);
            then(saveProjectMemberPort).should(never()).saveAll(any());
            assertThat(round.isAutoDecisionExecuted()).isFalse();
        }

        @ParameterizedTest
        @EnumSource(value = ProjectApplicationStatus.class, names = {"SUBMITTED", "REJECTED"})
        void 발표_전에는_PM_결정과_처리정보를_유지하고_최소선발_대상만_PENDING_PUBLICATION으로_생성한다(
            ProjectApplicationStatus originalStatus
        ) {
            // given
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            ReflectionTestUtils.setField(round, "resultPublishAt", ROUND_DECISION_DEADLINE.plusSeconds(7200));
            Project project = projectWithId(PROJECT_ID);
            ProjectApplication app1 = application(101L, 11L, originalStatus, project, round);
            ProjectApplication app2 = application(102L, 12L, originalStatus, project, round);
            Instant decidedAt = Instant.now().minusSeconds(120);
            for (ProjectApplication app : List.of(app1, app2)) {
                ReflectionTestUtils.setField(app, "statusChangedAt", decidedAt);
                ReflectionTestUtils.setField(app, "statusChangedMemberId", 1000L);
                ReflectionTestUtils.setField(app, "statusChangeReason", "PM 결정");
            }
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of(app1, app2));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(11L, challenger(11L, ChallengerPart.DESIGN),
                    12L, challenger(12L, ChallengerPart.DESIGN)));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(partQuota(project, ChallengerPart.DESIGN, 1L))));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            for (ProjectApplication app : List.of(app1, app2)) {
                assertThat(app.getStatus()).isEqualTo(originalStatus);
                assertThat(app.getStatusChangedAt()).isEqualTo(decidedAt);
                assertThat(app.getStatusChangedMemberId()).isEqualTo(1000L);
                assertThat(app.getStatusChangeReason()).isEqualTo("PM 결정");
            }
            then(saveProjectMemberPort).should().saveAll(approvedMembersCaptor.capture());
            assertThat(approvedMembersCaptor.getValue()).singleElement().satisfies(member -> {
                assertThat(member.getStatus()).isEqualTo(ProjectMemberStatus.PENDING_PUBLICATION);
                assertThat(member.getApplication()).isIn(app1, app2);
                assertThat(member.getAssignedMatchingRound()).isSameAs(round);
            });
            then(saveProjectApplicationPort).should(never()).saveAll(any());
            assertThat(round.getAutoDecisionExecutedAt()).isNotNull();
        }

        @Test
        void 차수가_이미_자동선발_실행됐으면_no_op() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            ReflectionTestUtils.setField(round, "autoDecisionExecutedAt", Instant.now());
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            then(loadProjectApplicationPort).should(never()).listByMatchingRoundId(any());
            then(saveProjectApplicationPort).should(never()).saveAll(any());
            then(saveProjectMemberPort).should(never()).saveAll(any());
        }

        @Test
        void 결정_마감_전이면_PROJECT_MATCHING_ROUND_NOT_FINALIZABLE() {
            ProjectMatchingRound round = futureDeadlineRound(MatchingType.PLAN_DESIGN);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);

            assertThatThrownBy(() -> sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID))
                .isInstanceOf(ProjectDomainException.class)
                .extracting("baseCode")
                .isEqualTo(ProjectErrorCode.PROJECT_MATCHING_ROUND_NOT_FINALIZABLE);
        }

        @Test
        void 지원자가_없으면_round만_executeAutoDecision_처리하고_종료() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of());

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            assertThat(round.getAutoDecisionExecutedAt()).isNotNull();
            assertThat(round.getAutoDecisionExecutedMemberId()).isEqualTo(EXECUTOR_MEMBER_ID);
            then(saveProjectApplicationPort).should(never()).saveAll(any());
            then(saveProjectMemberPort).should(never()).saveAll(any());
        }

        @Test
        void 디자이너_차수_지원자_2명_PM_미결정시_random_1명_합격_및_member_추가() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            Project project = projectWithId(PROJECT_ID);
            ProjectApplication app1 = application(101L, 11L, ProjectApplicationStatus.SUBMITTED, project, round);
            ProjectApplication app2 = application(102L, 12L, ProjectApplicationStatus.SUBMITTED, project, round);

            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID))
                .willReturn(List.of(app1, app2));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(
                    11L, challenger(11L, ChallengerPart.DESIGN),
                    12L, challenger(12L, ChallengerPart.DESIGN)
                ));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(partQuota(project, ChallengerPart.DESIGN, 1L))));

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            long approvedCount = List.of(app1, app2).stream()
                .filter(a -> a.getStatus() == ProjectApplicationStatus.APPROVED).count();
            long rejectedCount = List.of(app1, app2).stream()
                .filter(a -> a.getStatus() == ProjectApplicationStatus.REJECTED).count();
            assertThat(approvedCount).isEqualTo(1);
            assertThat(rejectedCount).isEqualTo(1);
            then(saveProjectMemberPort).should().saveAll(any());
            assertThat(round.getAutoDecisionExecutedAt()).isNotNull();
        }

        @Test
        void PM이_이미_충분히_APPROVED했으면_SUBMITTED는_REJECTED로_확정되고_새_member는_PM_APPROVED만큼만_추가() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            Project project = projectWithId(PROJECT_ID);
            ProjectApplication approved = application(101L, 11L, ProjectApplicationStatus.APPROVED, project, round);
            ProjectApplication submitted = application(102L, 12L, ProjectApplicationStatus.SUBMITTED, project, round);

            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID))
                .willReturn(List.of(approved, submitted));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(
                    11L, challenger(11L, ChallengerPart.DESIGN),
                    12L, challenger(12L, ChallengerPart.DESIGN)
                ));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(partQuota(project, ChallengerPart.DESIGN, 1L))));

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            assertThat(approved.getStatus()).isEqualTo(ProjectApplicationStatus.APPROVED);
            assertThat(submitted.getStatus()).isEqualTo(ProjectApplicationStatus.REJECTED);
            @SuppressWarnings("unchecked")
            ArgumentCaptor<java.util.Collection<ProjectMember>> captor = ArgumentCaptor.forClass(java.util.Collection.class);
            then(saveProjectMemberPort).should().saveAll(captor.capture());
            assertThat(captor.getValue()).extracting(ProjectMember::getMemberId).containsExactly(11L);
            assertThat(captor.getValue()).extracting(ProjectMember::getApplication).containsExactly(approved);
        }

        @Test
        void PM이_모두_REJECTED한_경우_REJECTED에서_random_1명_override하여_member_추가() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            Project project = projectWithId(PROJECT_ID);
            ProjectApplication rejected1 = application(101L, 11L, ProjectApplicationStatus.REJECTED, project, round);
            ProjectApplication rejected2 = application(102L, 12L, ProjectApplicationStatus.REJECTED, project, round);

            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID))
                .willReturn(List.of(rejected1, rejected2));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(
                    11L, challenger(11L, ChallengerPart.DESIGN),
                    12L, challenger(12L, ChallengerPart.DESIGN)
                ));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(partQuota(project, ChallengerPart.DESIGN, 1L))));

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            long approvedCount = List.of(rejected1, rejected2).stream()
                .filter(a -> a.getStatus() == ProjectApplicationStatus.APPROVED).count();
            assertThat(approvedCount).isEqualTo(1);
            then(saveProjectMemberPort).should().saveAll(any());
        }

        @Test
        void 의무_없는_케이스_지원자_1명_DESIGN은_REJECTED_확정되고_member_추가_없음() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            Project project = projectWithId(PROJECT_ID);
            ProjectApplication app = application(101L, 11L, ProjectApplicationStatus.SUBMITTED, project, round);

            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of(app));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(11L, challenger(11L, ChallengerPart.DESIGN)));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(partQuota(project, ChallengerPart.DESIGN, 1L))));

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            assertThat(app.getStatus()).isEqualTo(ProjectApplicationStatus.REJECTED);
            then(saveProjectMemberPort).should(never()).saveAll(any());
        }

        @Test
        void 개발자_차수_프로젝트_파트별로_정책_독립적으로_적용된다() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DEVELOPER);
            Project project = projectWithId(PROJECT_ID);
            ProjectApplication web1 = application(201L, 21L, ProjectApplicationStatus.SUBMITTED, project, round);
            ProjectApplication web2 = application(202L, 22L, ProjectApplicationStatus.SUBMITTED, project, round);
            ProjectApplication ios1 = application(203L, 23L, ProjectApplicationStatus.SUBMITTED, project, round);

            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID))
                .willReturn(List.of(web1, web2, ios1));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(
                    21L, challenger(21L, ChallengerPart.WEB),
                    22L, challenger(22L, ChallengerPart.WEB),
                    23L, challenger(23L, ChallengerPart.IOS)
                ));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(
                    partQuota(project, ChallengerPart.WEB, 2L),
                    partQuota(project, ChallengerPart.IOS, 4L)
                )));

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // WEB: 지원자 2명, TO 2 (100% 이상) → ceil(2*0.5) = 1명 합격 의무
            long webApproved = List.of(web1, web2).stream()
                .filter(a -> a.getStatus() == ProjectApplicationStatus.APPROVED).count();
            assertThat(webApproved).isEqualTo(1);

            // IOS: 지원자 1명, TO 4 (25% 이하) → 의무 없음, 모두 REJECTED
            assertThat(ios1.getStatus()).isEqualTo(ProjectApplicationStatus.REJECTED);
        }

        @Test
        void DRAFT_또는_CANCELLED_상태_application은_정책_입력에서_제외된다() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            Project project = projectWithId(PROJECT_ID);
            ProjectApplication submitted = application(101L, 11L, ProjectApplicationStatus.SUBMITTED, project, round);
            ProjectApplication draft = application(102L, 12L, ProjectApplicationStatus.DRAFT, project, round);

            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID))
                .willReturn(List.of(submitted, draft));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(11L, challenger(11L, ChallengerPart.DESIGN)));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(partQuota(project, ChallengerPart.DESIGN, 1L))));

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            assertThat(draft.getStatus()).isEqualTo(ProjectApplicationStatus.DRAFT);
            assertThat(submitted.getStatus()).isEqualTo(ProjectApplicationStatus.REJECTED);
        }

        @Test
        void 정책이_없는_MatchingType이면_PROJECT_MATCHING_ROUND_POLICY_NOT_FOUND() {
            ProjectMatchingRoundFinalizationCommandService sutWithoutPolicy =
                new ProjectMatchingRoundFinalizationCommandService(
                    loadProjectMatchingRoundPort,
                    lockProjectMatchingPort,
                    loadProjectApplicationPort,
                    saveProjectApplicationPort,
                    loadProjectPort,
                    loadProjectPartQuotaPort,
                    loadProjectMemberPort,
                    saveProjectMemberPort,
                    List.<MatchingDecisionPolicy>of(),
                    new Random(42L),
                    getChallengerRoleUseCase,
                    getChallengerUseCase,
                    getMemberUseCase,
                    matchingChapterResolver,
                    scheduleRandomMatchingPort,
                    getChapterUseCase
                );
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);

            assertThatThrownBy(() -> sutWithoutPolicy.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID))
                .isInstanceOf(ProjectDomainException.class)
                .extracting("baseCode")
                .isEqualTo(ProjectErrorCode.PROJECT_MATCHING_ROUND_POLICY_NOT_FOUND);
        }

        @Test
        void 자동_선발_실행_정보가_round에_기록된다_운영진_호출() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of());

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            assertThat(round.getAutoDecisionExecutedAt()).isNotNull();
            assertThat(round.getAutoDecisionExecutedMemberId()).isEqualTo(EXECUTOR_MEMBER_ID);
        }

        @Test
        void 자동_선발_실행_정보가_round에_기록된다_스케줄러_호출_null() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of());

            sut.autoDecide(ROUND_ID, null);

            assertThat(round.getAutoDecisionExecutedAt()).isNotNull();
            assertThat(round.getAutoDecisionExecutedMemberId()).isNull();
        }

        @Test
        void 스케줄러_호출은_권한_검증을_우회한다_executedByMemberId_null() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of());

            sut.autoDecide(ROUND_ID, null);

            then(getChapterUseCase).should(never()).getGisuIdByChapterId(any());
        }

        @Test
        void system_role_super_admin은_challenger_role_없이_차수를_확정한다() {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of());
            given(getChallengerRoleUseCase.isSuperAdmin(EXECUTOR_MEMBER_ID)).willReturn(true);

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            assertThat(round.getAutoDecisionExecutedMemberId()).isEqualTo(EXECUTOR_MEMBER_ID);
            then(getChallengerRoleUseCase).should(never()).isCentralCoreInGisu(EXECUTOR_MEMBER_ID, 5L);
        }

        @Test
        void 운영진이_아닌_사용자가_호출하면_PROJECT_MATCHING_ROUND_ACCESS_DENIED() {
            Long unauthorizedMemberId = 555L;
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);

            assertThatThrownBy(() -> sut.autoDecide(ROUND_ID, unauthorizedMemberId))
                .isInstanceOf(ProjectDomainException.class)
                .extracting("baseCode")
                .isEqualTo(ProjectErrorCode.PROJECT_MATCHING_ROUND_ACCESS_DENIED);
        }

        @Test
        void 다른_지부_지부장이_호출하면_PROJECT_MATCHING_ROUND_ACCESS_DENIED() {
            Long otherChapterPresidentId = 777L;
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            ReflectionTestUtils.setField(round, "chapterId", 1L);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(getChallengerRoleUseCase.isChapterPresidentInGisu(otherChapterPresidentId, GISU_ID, 99L))
                .willReturn(true);

            assertThatThrownBy(() -> sut.autoDecide(ROUND_ID, otherChapterPresidentId))
                .isInstanceOf(ProjectDomainException.class)
                .extracting("baseCode")
                .isEqualTo(ProjectErrorCode.PROJECT_MATCHING_ROUND_ACCESS_DENIED);
        }

        @Test
        void 본인_지부_지부장은_권한_통과한다() {
            Long chapterPresidentId = 888L;
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DESIGN);
            ReflectionTestUtils.setField(round, "chapterId", 1L);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of());
            given(getChallengerRoleUseCase.isChapterPresidentInGisu(chapterPresidentId, GISU_ID, 1L))
                .willReturn(true);

            sut.autoDecide(ROUND_ID, chapterPresidentId);

            assertThat(round.getAutoDecisionExecutedAt()).isNotNull();
        }

        @Test
        void 이전_차수_active_멤버가_있으면_남은_TO_기준으로_정책이_적용된다() {
            // 개발자 매칭, 전체 TO 6, 이전 차수까지 ACTIVE WEB 4명 → 남은 TO 2
            // 본 차수 지원자 4명 → 4 vs 남은 TO 2 → 100% 이상 → 의무 ceil(2 * 0.5) = 1명
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DEVELOPER);
            Project project = projectWithId(PROJECT_ID);
            ProjectApplication app1 = application(201L, 21L, ProjectApplicationStatus.SUBMITTED, project, round);
            ProjectApplication app2 = application(202L, 22L, ProjectApplicationStatus.SUBMITTED, project, round);
            ProjectApplication app3 = application(203L, 23L, ProjectApplicationStatus.SUBMITTED, project, round);
            ProjectApplication app4 = application(204L, 24L, ProjectApplicationStatus.SUBMITTED, project, round);

            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID))
                .willReturn(List.of(app1, app2, app3, app4));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(
                    21L, challenger(21L, ChallengerPart.WEB),
                    22L, challenger(22L, ChallengerPart.WEB),
                    23L, challenger(23L, ChallengerPart.WEB),
                    24L, challenger(24L, ChallengerPart.WEB)
                ));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(partQuota(project, ChallengerPart.WEB, 6L))));
            given(loadProjectMemberPort.countAssignedByProjectIdsGroupByProjectIdAndPart(any()))
                .willReturn(Map.of(PROJECT_ID, Map.of(ChallengerPart.WEB, 4L)));

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            long approvedCount = List.of(app1, app2, app3, app4).stream()
                .filter(a -> a.getStatus() == ProjectApplicationStatus.APPROVED).count();
            assertThat(approvedCount).isEqualTo(1);
        }

        @ParameterizedTest
        @CsvSource({"PLAN_DESIGN, DESIGN", "PLAN_DEVELOPER, WEB", "PLAN_DEVELOPER, WEB_PRODUCT_ENGINEER",
            "PLAN_DEVELOPER, MOBILE_PRODUCT_ENGINEER"})
        void 잔여_정원이_없으면_지원자를_불합격_처리하고_멤버를_추가하지_않는다(MatchingType type, ChallengerPart part) {
            // 디자인·개발 매칭, 전체 TO 6, 기존 배정 인원 6명 → 남은 TO 0
            // 본 차수 지원자 2명 → 남은 TO 0 → 추가 선발 불가 → SUBMITTED 모두 REJECTED
            ProjectMatchingRound round = expiredRound(type);
            Project project = projectWithId(PROJECT_ID);
            ProjectApplication app1 = application(201L, 21L, ProjectApplicationStatus.SUBMITTED, project, round);
            ProjectApplication app2 = application(202L, 22L, ProjectApplicationStatus.SUBMITTED, project, round);

            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID))
                .willReturn(List.of(app1, app2));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(Map.of(
                    21L, challenger(21L, part),
                    22L, challenger(22L, part)
                ));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(partQuota(project, part, 6L))));
            given(loadProjectMemberPort.countAssignedByProjectIdsGroupByProjectIdAndPart(any()))
                .willReturn(Map.of(PROJECT_ID, Map.of(part, 6L)));

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            assertThat(app1.getStatus()).isEqualTo(ProjectApplicationStatus.REJECTED);
            assertThat(app2.getStatus()).isEqualTo(ProjectApplicationStatus.REJECTED);
            then(saveProjectMemberPort).should(never()).saveAll(any());
        }

        @Test
        void active_멤버가_없으면_전체_TO_기준으로_정책이_적용된다() {
            // 1차 매칭이라 active 0. 전체 TO 6, 지원자 6 → 100% 이상 → 의무 ceil(6 * 0.5) = 3명
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DEVELOPER);
            Project project = projectWithId(PROJECT_ID);
            List<ProjectApplication> apps = new ArrayList<>();
            Map<Long, ChallengerInfo> challengerByMember = new java.util.HashMap<>();
            for (long i = 1; i <= 6; i++) {
                ProjectApplication app = application(200L + i, 20L + i, ProjectApplicationStatus.SUBMITTED, project, round);
                apps.add(app);
                challengerByMember.put(20L + i, challenger(20L + i, ChallengerPart.WEB));
            }

            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(apps);
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong()))
                .willReturn(challengerByMember);
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(partQuota(project, ChallengerPart.WEB, 6L))));
            given(loadProjectMemberPort.countAssignedByProjectIdsGroupByProjectIdAndPart(any()))
                .willReturn(Map.of());

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            long approvedCount = apps.stream()
                .filter(a -> a.getStatus() == ProjectApplicationStatus.APPROVED).count();
            assertThat(approvedCount).isEqualTo(3);
        }

        @ParameterizedTest
        @EnumSource(value = MatchingPhase.class, names = {"SECOND", "THIRD"})
        void 일반_차수_종료_후에는_잔여_TO_랜덤_매칭을_하지_않는다(MatchingPhase phase) {
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DEVELOPER, phase);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of());

            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            then(loadProjectPort).should(never()).listByChapterIdAndStatus(any(), any());
            then(getChallengerUseCase).should(never()).listByChapterId(any());
            then(saveProjectMemberPort).should(never()).saveAll(any());
        }
    }

    @Nested
    class SchoolPreference {

        @ParameterizedTest
        @CsvSource({"WEB_PRODUCT_ENGINEER, MOBILE_PRODUCT_ENGINEER", "MOBILE_PRODUCT_ENGINEER, WEB_PRODUCT_ENGINEER"})
        void 다른_파트의_APPROVED_지원자도_보충_선발_전에_학교_집계에_반영한다(
            ChallengerPart candidatePart, ChallengerPart approvedPart
        ) {
            // given
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DEVELOPER);
            Project project = projectWithId(PROJECT_ID);
            ProjectApplication first = application(201L, 31L, ProjectApplicationStatus.SUBMITTED, project, round);
            ProjectApplication second = application(202L, 32L, ProjectApplicationStatus.SUBMITTED, project, round);
            ProjectApplication approved = application(203L, 33L, ProjectApplicationStatus.APPROVED, project, round);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(List.of(first, second, approved));
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong())).willReturn(Map.of(
                31L, challenger(31L, candidatePart), 32L, challenger(32L, candidatePart), 33L, challenger(33L, approvedPart)));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any())).willReturn(Map.of(PROJECT_ID,
                List.of(partQuota(project, candidatePart, 2L), partQuota(project, approvedPart, 2L))));
            willReturn(Map.of(999L, 99L, 31L, 1L, 32L, 2L, 33L, 1L)).given(getMemberUseCase).findAllSchoolIdsByIds(any());

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(approvedMembersCaptor.capture());
            assertThat(approvedMembersCaptor.getValue()).extracting(ProjectMember::getMemberId)
                .containsExactlyInAnyOrder(32L, 33L);
        }

        @Test
        void 다른_파트에서_방금_선발한_인원도_다음_파트의_선발에_반영한다() {
            // given
            ProjectMatchingRound round = expiredRound(MatchingType.PLAN_DEVELOPER);
            Project project = projectWithId(PROJECT_ID);
            List<ProjectApplication> applicants = List.of(
                application(201L, 31L, ProjectApplicationStatus.SUBMITTED, project, round),
                application(202L, 32L, ProjectApplicationStatus.SUBMITTED, project, round),
                application(203L, 33L, ProjectApplicationStatus.SUBMITTED, project, round),
                application(204L, 34L, ProjectApplicationStatus.SUBMITTED, project, round));
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectApplicationPort.listByMatchingRoundId(ROUND_ID)).willReturn(applicants);
            given(getChallengerUseCase.batchGetByMemberIdsAndGisuId(any(), anyLong())).willReturn(Map.of(
                31L, challenger(31L, ChallengerPart.WEB_PRODUCT_ENGINEER),
                32L, challenger(32L, ChallengerPart.WEB_PRODUCT_ENGINEER),
                33L, challenger(33L, ChallengerPart.MOBILE_PRODUCT_ENGINEER),
                34L, challenger(34L, ChallengerPart.MOBILE_PRODUCT_ENGINEER)));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any())).willReturn(Map.of(PROJECT_ID,
                List.of(partQuota(project, ChallengerPart.WEB_PRODUCT_ENGINEER, 2L),
                    partQuota(project, ChallengerPart.MOBILE_PRODUCT_ENGINEER, 2L))));
            Map<Long, Long> schoolIds = Map.of(999L, 99L, 31L, 1L, 32L, 2L, 33L, 2L, 34L, 1L);
            willReturn(schoolIds).given(getMemberUseCase).findAllSchoolIdsByIds(any());

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(approvedMembersCaptor.capture());
            assertThat(approvedMembersCaptor.getValue()).hasSize(2);
            assertThat(approvedMembersCaptor.getValue()).extracting(member -> schoolIds.get(member.getMemberId()))
                .containsExactlyInAnyOrder(1L, 2L);
        }
    }

    @Nested
    class RandomAssignment {

        @Captor
        ArgumentCaptor<Collection<ProjectMember>> membersCaptor;

        Project project;
        ProjectMatchingRound round;

        @BeforeEach
        void prepareProject() {
            project = projectWithId(PROJECT_ID);
            ReflectionTestUtils.setField(project, "chapterId", 1L);
            ReflectionTestUtils.setField(project, "status", ProjectStatus.IN_PROGRESS);
            given(loadProjectPort.listByChapterIdAndStatus(1L, ProjectStatus.IN_PROGRESS))
                .willReturn(List.of(project));
        }

        @ParameterizedTest
        @CsvSource({
            "PLAN_DESIGN, DESIGN, WEB_PRODUCT_ENGINEER",
            "PLAN_DEVELOPER, WEB_PRODUCT_ENGINEER, DESIGN",
            "PLAN_DEVELOPER, MOBILE_PRODUCT_ENGINEER, DESIGN"
        })
        void 매칭_유형에_해당하는_파트를_PENDING_PUBLICATION_상태로_배정한다(
            MatchingType type, ChallengerPart part, ChallengerPart otherPart
        ) {
            // given
            givenRound(type);
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(
                    partQuota(project, part, 1L), partQuota(project, otherPart, 1L))));
            givenCandidates(randomCandidate(31L, part), randomCandidate(32L, otherPart));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(membersCaptor.capture());
            assertThat(membersCaptor.getValue()).singleElement().satisfies(member -> {
                assertThat(member.getMemberId()).isEqualTo(31L);
                assertThat(member.getPart()).isEqualTo(part);
                assertThat(member.getProject()).isSameAs(project);
                assertThat(member.getAssignedMatchingRound()).isSameAs(round);
                assertThat(member.getApplication()).isNull();
                assertThat(member.getStatus()).isEqualTo(ProjectMemberStatus.PENDING_PUBLICATION);
            });
        }

        @ParameterizedTest
        @EnumSource(value = ChallengerPart.class, names = {"WEB_PRODUCT_ENGINEER", "MOBILE_PRODUCT_ENGINEER"})
        void 기존_배정_인원을_제외한_잔여_정원만큼만_배정한다(ChallengerPart part) {
            // given
            givenRound(MatchingType.PLAN_DEVELOPER);
            givenQuota(part, 2L);
            given(loadProjectMemberPort.countAssignedByProjectIdsGroupByProjectIdAndPart(any()))
                .willReturn(Map.of(PROJECT_ID, Map.of(part, 1L)));
            givenCandidates(randomCandidate(31L, part), randomCandidate(32L, part));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(membersCaptor.capture());
            assertThat(membersCaptor.getValue()).singleElement().satisfies(member -> {
                assertThat(member.getMemberId()).isIn(31L, 32L);
                assertThat(member.getPart()).isEqualTo(part);
            });
        }

        @ParameterizedTest
        @EnumSource(value = ChallengerPart.class, names = {"WEB_PRODUCT_ENGINEER", "MOBILE_PRODUCT_ENGINEER"})
        void 이미_배정된_회원은_빈자리가_있어도_다시_배정하지_않는다(ChallengerPart part) {
            // given
            givenRound(MatchingType.PLAN_DEVELOPER);
            givenQuota(part, 2L);
            given(loadProjectMemberPort.listAssignedMemberIdsByGisuId(GISU_ID)).willReturn(List.of(20L));
            givenCandidates(randomCandidate(20L, part), randomCandidate(31L, part));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(membersCaptor.capture());
            assertThat(membersCaptor.getValue()).extracting(ProjectMember::getMemberId).containsExactly(31L);
        }

        @Test
        void 프로젝트_미참여자는_랜덤_매칭에서_배정하지_않는다() {
            // given
            ChallengerPart part = ChallengerPart.WEB_PRODUCT_ENGINEER;
            givenRound(MatchingType.PLAN_DEVELOPER);
            givenQuota(part, 4L);
            givenCandidates(randomCandidate(31L, part), randomCandidate(32L, part, true));
            given(matchingChapterResolver.deltaOf(1L))
                .willReturn(new ChapterTransferDelta(Set.of(),
                    List.of(randomCandidate(33L, part), randomCandidate(34L, part, true))));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(membersCaptor.capture());
            assertThat(membersCaptor.getValue()).extracting(ProjectMember::getMemberId)
                .containsExactlyInAnyOrder(31L, 33L);
        }

        @ParameterizedTest
        @EnumSource(value = ChallengerPart.class, names = {"WEB_PRODUCT_ENGINEER", "MOBILE_PRODUCT_ENGINEER"})
        void 정원이_가득_차면_추가로_배정하지_않는다(ChallengerPart part) {
            // given
            givenRound(MatchingType.PLAN_DEVELOPER);
            givenQuota(part, 1L);
            given(loadProjectMemberPort.countAssignedByProjectIdsGroupByProjectIdAndPart(any()))
                .willReturn(Map.of(PROJECT_ID, Map.of(part, 1L)));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should(never()).saveAll(any());
            assertThat(round.isAutoDecisionExecuted()).isTrue();
        }

        @Test
        void 파트가_없는_챌린저는_개발자_랜덤_매칭에서_배정하지_않는다() {
            // given
            ChallengerPart part = ChallengerPart.WEB_PRODUCT_ENGINEER;
            givenRound(MatchingType.PLAN_DEVELOPER);
            givenQuota(part, 2L);
            givenCandidates(randomCandidate(31L, null), randomCandidate(32L, part));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(membersCaptor.capture());
            assertThat(membersCaptor.getValue()).extracting(ProjectMember::getMemberId).containsExactly(32L);
        }

        @Test
        void 웹과_모바일_후보는_각자_파트의_정원이_있는_프로젝트에_배정한다() {
            // given
            givenRound(MatchingType.PLAN_DEVELOPER);
            Project mobileProject = projectWithId(101L);
            ReflectionTestUtils.setField(mobileProject, "chapterId", 1L);
            ReflectionTestUtils.setField(mobileProject, "status", ProjectStatus.IN_PROGRESS);
            given(loadProjectPort.listByChapterIdAndStatus(1L, ProjectStatus.IN_PROGRESS))
                .willReturn(List.of(project, mobileProject));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(
                    PROJECT_ID, List.of(partQuota(project, ChallengerPart.WEB_PRODUCT_ENGINEER, 1L)),
                    101L, List.of(partQuota(mobileProject, ChallengerPart.MOBILE_PRODUCT_ENGINEER, 1L))));
            givenCandidates(randomCandidate(31L, ChallengerPart.WEB_PRODUCT_ENGINEER),
                randomCandidate(32L, ChallengerPart.MOBILE_PRODUCT_ENGINEER));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(membersCaptor.capture());
            assertThat(membersCaptor.getValue()).extracting(
                    ProjectMember::getMemberId, member -> member.getProject().getId(), ProjectMember::getPart)
                .containsExactlyInAnyOrder(
                    tuple(31L, PROJECT_ID, ChallengerPart.WEB_PRODUCT_ENGINEER),
                    tuple(32L, 101L, ChallengerPart.MOBILE_PRODUCT_ENGINEER));
        }

        @ParameterizedTest
        @CsvSource({"PLAN_DESIGN, DESIGN", "PLAN_DEVELOPER, WEB_PRODUCT_ENGINEER", "PLAN_DEVELOPER, MOBILE_PRODUCT_ENGINEER"})
        void 다른_파트의_기존_구성원을_포함해_학교가_덜_중복되는_프로젝트에_배정한다(
            MatchingType type, ChallengerPart part
        ) {
            // given
            givenRound(type);
            Project otherProject = projectWithId(101L);
            given(loadProjectPort.listByChapterIdAndStatus(1L, ProjectStatus.IN_PROGRESS))
                .willReturn(List.of(project, otherProject));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any())).willReturn(Map.of(
                PROJECT_ID, List.of(partQuota(project, part, 1L)),
                101L, List.of(partQuota(otherProject, part, 1L))));
            given(loadProjectMemberPort.listAssignedMemberIdsByProjectIds(any()))
                .willReturn(Map.of(PROJECT_ID, Set.of(20L, 21L), 101L, Set.of(22L)));
            willReturn(Map.of(999L, 99L, 20L, 1L, 21L, 1L, 22L, 1L, 31L, 1L)).given(getMemberUseCase).findAllSchoolIdsByIds(any());
            givenCandidates(randomCandidate(31L, part));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(membersCaptor.capture());
            assertThat(membersCaptor.getValue()).singleElement().satisfies(member -> {
                assertThat(member.getMemberId()).isEqualTo(31L);
                assertThat(member.getProject().getId()).isEqualTo(101L);
                assertThat(member.getPart()).isEqualTo(part);
            });
        }

        @Test
        void PO의_학교도_프로젝트_선택에_반영한다() {
            // given
            givenRound(MatchingType.PLAN_DEVELOPER);
            Project otherProject = projectWithId(101L);
            ReflectionTestUtils.setField(otherProject, "productOwnerMemberId", 998L);
            given(loadProjectPort.listByChapterIdAndStatus(1L, ProjectStatus.IN_PROGRESS))
                .willReturn(List.of(project, otherProject));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any())).willReturn(Map.of(
                PROJECT_ID, List.of(partQuota(project, ChallengerPart.WEB_PRODUCT_ENGINEER, 1L)),
                101L, List.of(partQuota(otherProject, ChallengerPart.WEB_PRODUCT_ENGINEER, 1L))));
            willReturn(Map.of(999L, 1L, 998L, 2L, 31L, 1L)).given(getMemberUseCase).findAllSchoolIdsByIds(any());
            givenCandidates(randomCandidate(31L, ChallengerPart.WEB_PRODUCT_ENGINEER));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(membersCaptor.capture());
            assertThat(membersCaptor.getValue()).singleElement()
                .extracting(member -> member.getProject().getId()).isEqualTo(101L);
        }

        @Test
        void 같은_학교_후보를_연속_배정할_때_직전_배정을_다음_선택에_반영한다() {
            // given
            Random random = mock(Random.class);
            given(random.nextInt(anyInt())).willReturn(0);
            ReflectionTestUtils.setField(sut, "matchingRandom", random);
            givenRound(MatchingType.PLAN_DEVELOPER);
            Project otherProject = projectWithId(101L);
            given(loadProjectPort.listByChapterIdAndStatus(1L, ProjectStatus.IN_PROGRESS))
                .willReturn(List.of(project, otherProject));
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any())).willReturn(Map.of(
                PROJECT_ID, List.of(partQuota(project, ChallengerPart.WEB_PRODUCT_ENGINEER, 2L)),
                101L, List.of(partQuota(otherProject, ChallengerPart.WEB_PRODUCT_ENGINEER, 2L))));
            willReturn(Map.of(999L, 99L, 31L, 1L, 32L, 1L)).given(getMemberUseCase).findAllSchoolIdsByIds(any());
            givenCandidates(randomCandidate(31L, ChallengerPart.WEB_PRODUCT_ENGINEER),
                randomCandidate(32L, ChallengerPart.WEB_PRODUCT_ENGINEER));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(membersCaptor.capture());
            assertThat(membersCaptor.getValue()).hasSize(2).extracting(member -> member.getProject().getId())
                .containsExactlyInAnyOrder(PROJECT_ID, 101L);
        }

        @Test
        void 실행한_랜덤_매칭을_다시_실행해도_추가로_저장하지_않는다() {
            // given
            givenRound(MatchingType.PLAN_DEVELOPER);
            givenQuota(ChallengerPart.WEB_PRODUCT_ENGINEER, 2L);
            givenCandidates(randomCandidate(31L, ChallengerPart.WEB_PRODUCT_ENGINEER));
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);
            Instant executedAt = round.getAutoDecisionExecutedAt();

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(membersCaptor.capture());
            assertThat(membersCaptor.getValue()).extracting(ProjectMember::getMemberId).containsExactly(31L);
            assertThat(round.getAutoDecisionExecutedAt()).isEqualTo(executedAt);
        }

        @Test
        void 개발자_랜덤_매칭은_3차_선발이_끝나도_공개_완료_전에는_실행할_수_없다() {
            Instant startsAt = Instant.now().minusSeconds(60);
            ProjectMatchingRound round = ProjectMatchingRound.create(
                "개발자 랜덤 매칭", null, MatchingType.PLAN_DEVELOPER, MatchingPhase.RANDOM_MATCHING, 1L,
                startsAt, startsAt.plusSeconds(72000), startsAt.plusSeconds(72000), startsAt.plusSeconds(79200));
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectMatchingRoundPort.listByChapterId(1L))
                .willReturn(List.of(thirdRound(MatchingType.PLAN_DEVELOPER, false), round));

            assertThatThrownBy(() -> sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID))
                .isInstanceOf(ProjectDomainException.class)
                .extracting("baseCode")
                .isEqualTo(ProjectErrorCode.PROJECT_MATCHING_ROUND_NOT_FINALIZABLE);
            then(getChallengerUseCase).should(never()).listByChapterId(any());
            assertThat(round.isAutoDecisionExecuted()).isFalse();
        }

        @Test
        void 같은_유형의_3차가_공개되면_조정_시작_전에도_랜덤_매칭을_실행할_수_있다() {
            // given
            givenRound(MatchingType.PLAN_DEVELOPER);
            ReflectionTestUtils.setField(round, "startsAt", Instant.now().plusSeconds(3600));
            givenQuota(ChallengerPart.WEB_PRODUCT_ENGINEER, 1L);
            givenCandidates(randomCandidate(31L, ChallengerPart.WEB_PRODUCT_ENGINEER));

            // when
            sut.autoDecide(ROUND_ID, EXECUTOR_MEMBER_ID);

            // then
            then(saveProjectMemberPort).should().saveAll(membersCaptor.capture());
            assertThat(membersCaptor.getValue()).extracting(ProjectMember::getMemberId).containsExactly(31L);
        }

        private void givenRound(MatchingType type) {
            Instant startsAt = Instant.now().minusSeconds(60);
            round = ProjectMatchingRound.create("랜덤 매칭", null, type, MatchingPhase.RANDOM_MATCHING, 1L,
                startsAt, startsAt.plusSeconds(72000), startsAt.plusSeconds(72000), startsAt.plusSeconds(79200));
            ReflectionTestUtils.setField(round, "id", ROUND_ID);
            given(loadProjectMatchingRoundPort.getByIdForUpdate(ROUND_ID)).willReturn(round);
            given(loadProjectMatchingRoundPort.listByChapterId(1L)).willReturn(List.of(thirdRound(type, true), round));
        }

        private void givenQuota(ChallengerPart part, Long capacity) {
            given(loadProjectPartQuotaPort.listByProjectIdsGroupedByProjectId(any()))
                .willReturn(Map.of(PROJECT_ID, List.of(partQuota(project, part, capacity))));
        }

        private void givenCandidates(ChallengerInfo... candidates) {
            given(getChallengerUseCase.listByChapterId(1L)).willReturn(List.of(candidates));
        }

        private ChallengerInfo randomCandidate(Long memberId, ChallengerPart part) {
            return randomCandidate(memberId, part, false);
        }

        private ChallengerInfo randomCandidate(Long memberId, ChallengerPart part, boolean nonParticipant) {
            return ChallengerInfo.builder()
                .memberId(memberId)
                .gisuId(GISU_ID)
                .part(part)
                .challengerStatus(ChallengerStatus.ACTIVE)
                .projectNonParticipant(nonParticipant)
                .build();
        }

    }

    private ProjectMatchingRound thirdRound(MatchingType type, boolean published) {
        Instant publishAt = Instant.now().minusSeconds(60);
        ProjectMatchingRound third = ProjectMatchingRound.create("3차", null, type, MatchingPhase.THIRD, 1L,
            publishAt.minusSeconds(14400), publishAt.minusSeconds(7200), publishAt.minusSeconds(3600), publishAt);
        third.executeAutoDecision(null);
        if (published) {
            third.publishResult(Instant.now());
        }
        return third;
    }

    private ProjectMatchingRound expiredRound(MatchingType type) {
        return expiredRound(type, MatchingPhase.FIRST);
    }

    private ProjectMatchingRound expiredRound(MatchingType type, MatchingPhase phase) {
        ProjectMatchingRound round = ProjectMatchingRound.create(
            "테스트 매칭", null,
            type, phase, 1L,
            Instant.now().minusSeconds(7_200),
            Instant.now().minusSeconds(3_600),
            ROUND_DECISION_DEADLINE,
            null
        );
        ReflectionTestUtils.setField(round, "id", ROUND_ID);
        return round;
    }

    private ProjectMatchingRound futureDeadlineRound(MatchingType type) {
        ProjectMatchingRound round = ProjectMatchingRound.create(
            "테스트 매칭", null,
            type, MatchingPhase.FIRST, 1L,
            Instant.now().minusSeconds(86_400),
            Instant.now().plusSeconds(43_200),
            Instant.now().plusSeconds(86_400),
            Instant.now().plusSeconds(93_600)
        );
        ReflectionTestUtils.setField(round, "id", ROUND_ID);
        return round;
    }

    private Project projectWithId(Long projectId) {
        Project project = Project.createDraft(GISU_ID, 2L, 999L, 7L, 999L);
        ReflectionTestUtils.setField(project, "id", projectId);
        return project;
    }

    private ProjectApplication application(
        Long id, Long applicantMemberId, ProjectApplicationStatus status,
        Project project, ProjectMatchingRound round
    ) {
        ProjectApplicationForm form = ProjectApplicationForm.create(project, 500L);
        ProjectApplication application = ProjectApplication.create(form, 999L, applicantMemberId, round);
        ReflectionTestUtils.setField(application, "id", id);
        ReflectionTestUtils.setField(application, "status", status);
        return application;
    }

    private ChallengerInfo challenger(Long memberId, ChallengerPart part) {
        return ChallengerInfo.builder()
            .challengerId(memberId * 10)
            .memberId(memberId)
            .gisuId(GISU_ID)
            .part(part)
            .challengerPoints(new ArrayList<>())
            .totalPoints(0.0)
            .build();
    }

    private ProjectPartQuota partQuota(Project project, ChallengerPart part, Long quota) {
        return ProjectPartQuota.create(project, part, quota, 999L);
    }


}
