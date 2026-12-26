package com.umc.product.notice.application.service.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.umc.product.authorization.application.port.in.CheckPermissionUseCase;
import com.umc.product.authorization.application.port.in.query.GetChallengerRoleUseCase;
import com.umc.product.authorization.domain.PermissionType;
import com.umc.product.authorization.domain.ResourcePermission;
import com.umc.product.authorization.domain.ResourceType;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.notice.application.port.in.command.ManageNoticeContentUseCase;
import com.umc.product.notice.application.port.in.command.dto.CreateNoticeCommand;
import com.umc.product.notice.application.port.in.command.dto.SendNoticeReminderCommand;
import com.umc.product.notice.application.port.in.command.dto.UpdateNoticeCommand;
import com.umc.product.notice.application.port.in.query.GetNoticeTargetUseCase;
import com.umc.product.notice.application.port.out.LoadNoticePort;
import com.umc.product.notice.application.port.out.ManageNoticeTargetPort;
import com.umc.product.notice.application.port.out.SaveNoticePort;
import com.umc.product.notice.application.port.out.SaveNoticeReadPort;
import com.umc.product.notice.application.port.out.SaveNoticeTargetPort;
import com.umc.product.notice.application.service.query.NoticeAudienceResolver;
import com.umc.product.notice.application.service.query.NoticeReadAudienceService;
import com.umc.product.notice.domain.Notice;
import com.umc.product.notice.domain.NoticeTarget;
import com.umc.product.notice.domain.NoticeTargetInfo;
import com.umc.product.notice.domain.enums.NoticeTab;
import com.umc.product.notice.domain.enums.UpmsNoticeType;
import com.umc.product.notice.domain.exception.NoticeDomainException;
import com.umc.product.notice.domain.exception.NoticeErrorCode;
import com.umc.product.notification.application.port.in.RequestFcmNotificationUseCase;
import com.umc.product.notification.application.port.in.dto.RequestFcmNotificationCommand;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

@ExtendWith(MockitoExtension.class)
@DisplayName("NoticeService - 공지 생성 및 재알림")
class NoticeServiceTest {

    private static final Long AUTHOR_MEMBER_ID = 100L;
    private static final Long GISU_ID = 9L;

    @Mock
    LoadNoticePort loadNoticePort;
    @Mock
    SaveNoticePort saveNoticePort;
    @Mock
    SaveNoticeTargetPort saveNoticeTargetPort;
    @Mock
    ManageNoticeTargetPort manageNoticeTargetPort;
    @Mock
    SaveNoticeReadPort saveNoticeReadPort;
    @Mock
    GetChallengerRoleUseCase getChallengerRoleUseCase;
    @Mock
    CheckPermissionUseCase checkPermissionUseCase;
    @Mock
    GetNoticeTargetUseCase getNoticeTargetUseCase;
    @Mock
    NoticeReadAudienceService noticeReadAudienceService;
    @Mock
    Clock clock;
    @Mock
    ManageNoticeContentUseCase manageNoticeContentUseCase;
    @Mock
    RequestFcmNotificationUseCase requestFcmNotificationUseCase;
    @Mock
    GetGisuUseCase getGisuUseCase;
    @Mock
    NoticeAudienceResolver noticeAudienceResolver;

    @InjectMocks
    NoticeService sut;

    @Test
    @DisplayName("요청한 챌린저 ID 중 공지 게시 대상이며 아직 읽지 않은 회원에게만 상세 딥링크를 보낸다")
    void 재알림_미확인_게시_대상에게만_발송() {
        // Given
        NoticeTargetInfo target = 재알림_대상_준비(NoticeTab.CHALLENGER);
        when(noticeAudienceResolver.resolveSelectedUnread(42L, target, Set.of(7L, 8L, 9L)))
            .thenReturn(List.of(70L));

        // When
        sut.remindNotice(new SendNoticeReminderCommand(AUTHOR_MEMBER_ID, 42L, List.of(7L, 8L, 9L, 7L)));

        // Then
        verify(checkPermissionUseCase).checkOrThrow(AUTHOR_MEMBER_ID,
            ResourcePermission.of(ResourceType.NOTICE, 42L, PermissionType.EDIT));
        ArgumentCaptor<RequestFcmNotificationCommand> captor =
            ArgumentCaptor.forClass(RequestFcmNotificationCommand.class);
        verify(requestFcmNotificationUseCase).request(captor.capture());
        assertThat(captor.getValue().deepLink()).isEqualTo("umc://notice/42");
        assertThat(captor.getValue().memberIds()).containsExactly(70L);
        assertThat(captor.getValue().recordHistory()).isTrue();
        verify(noticeAudienceResolver, never()).resolve(any());
        verifyNoInteractions(noticeReadAudienceService);
    }

    @Test
    @DisplayName("공지 수정 권한이 없는 회원의 재알림 요청은 수신자를 조회하기 전에 거부한다")
    void 재알림_발송_권한_없음() {
        공지_조회_준비();
        doThrow(new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED))
            .when(checkPermissionUseCase).checkOrThrow(200L,
                ResourcePermission.of(ResourceType.NOTICE, 42L, PermissionType.EDIT));

        assertThatThrownBy(() -> sut.remindNotice(new SendNoticeReminderCommand(200L, 42L, List.of(7L))))
            .isInstanceOf(AuthorizationDomainException.class);
        verifyNoInteractions(getNoticeTargetUseCase, noticeReadAudienceService, saveNoticePort,
            requestFcmNotificationUseCase);
    }

    @ParameterizedTest
    @EnumSource(value = NoticeTab.class, names = "CHALLENGER", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("작성자도 운영진 공지 재알림을 보낼 수 없다")
    void 운영진_공지_재알림_차단(NoticeTab tab) {
        재알림_대상_준비(tab);

        assertThatThrownBy(() -> sut.remindNotice(new SendNoticeReminderCommand(AUTHOR_MEMBER_ID, 42L, List.of(7L))))
            .isInstanceOf(NoticeDomainException.class)
            .extracting("baseCode").isEqualTo(NoticeErrorCode.INVALID_NOTICE_STATUS_FOR_REMINDER);
        verifyNoInteractions(noticeAudienceResolver, noticeReadAudienceService, saveNoticePort,
            requestFcmNotificationUseCase);
    }

    @Test
    @DisplayName("요청한 회원 중 미확인 게시 대상이 없으면 일일 횟수를 차감하지 않고 거부한다")
    void 재알림_실제_대상_없음() {
        NoticeTargetInfo target = 재알림_대상_준비(NoticeTab.CHALLENGER);
        when(noticeAudienceResolver.resolveSelectedUnread(42L, target, Set.of(7L, 8L))).thenReturn(List.of());

        SendNoticeReminderCommand command = new SendNoticeReminderCommand(AUTHOR_MEMBER_ID, 42L, List.of(7L, 8L));
        assertThatThrownBy(() -> sut.remindNotice(command))
            .isInstanceOf(NoticeDomainException.class)
            .extracting("baseCode").isEqualTo(NoticeErrorCode.NO_UNREAD_REMINDER_TARGET);

        verifyNoInteractions(saveNoticePort, requestFcmNotificationUseCase);
    }

    @ParameterizedTest
    @MethodSource("한국_날짜_자정_경계")
    @DisplayName("같은 한국 날짜에 전체 재알림을 이미 보낸 공지는 다시 발송하지 않는다")
    void 재알림_일일_한도(Instant now, LocalDate koreanDate) {
        NoticeTargetInfo target = 재알림_대상_준비(NoticeTab.CHALLENGER);
        when(noticeAudienceResolver.resolve(target)).thenReturn(List.of(70L));
        when(noticeReadAudienceService.listAllUnreadRecipientMemberIds(42L)).thenReturn(List.of(70L));
        when(clock.instant()).thenReturn(now);
        when(saveNoticePort.tryReserveReminder(42L, koreanDate)).thenReturn(false);

        assertThatThrownBy(() -> sut.remindAllUnread(42L, AUTHOR_MEMBER_ID))
            .isInstanceOf(NoticeDomainException.class)
            .extracting("baseCode").isEqualTo(NoticeErrorCode.REMINDER_DAILY_LIMIT_REACHED);
        verifyNoInteractions(requestFcmNotificationUseCase);
    }

    private static Stream<Arguments> 한국_날짜_자정_경계() {
        return Stream.of(
            Arguments.of(Instant.parse("2026-11-23T14:59:59Z"), LocalDate.of(2026, 11, 23)),
            Arguments.of(Instant.parse("2026-11-23T15:00:00Z"), LocalDate.of(2026, 11, 24)));
    }

    @Test
    @DisplayName("선택 재알림은 권한과 대상을 검증하고 일일 한도를 사용하지 않는다")
    void 기존_재알림_요청은_반복_발송할_수_있다() {
        NoticeTargetInfo target = 재알림_대상_준비(NoticeTab.CHALLENGER);
        when(noticeAudienceResolver.resolveSelectedUnread(42L, target, Set.of(7L))).thenReturn(List.of(70L));
        SendNoticeReminderCommand command = new SendNoticeReminderCommand(AUTHOR_MEMBER_ID, 42L, List.of(7L));

        sut.remindNotice(command);
        sut.remindNotice(command);

        verify(checkPermissionUseCase, times(2)).checkOrThrow(AUTHOR_MEMBER_ID,
            ResourcePermission.of(ResourceType.NOTICE, 42L, PermissionType.EDIT));
        verify(requestFcmNotificationUseCase, times(2)).request(any());
        verifyNoInteractions(saveNoticePort, clock);
    }

    private NoticeTargetInfo 재알림_대상_준비(NoticeTab tab) {
        공지_조회_준비();
        NoticeTargetInfo target = new NoticeTargetInfo(GISU_ID, null, null, List.of(), tab);
        when(getNoticeTargetUseCase.findByNoticeId(42L)).thenReturn(target);
        return target;
    }

    private void 공지_조회_준비() {
        Notice notice = Notice.create("제목", "내용", AUTHOR_MEMBER_ID, false, false);
        ReflectionTestUtils.setField(notice, "id", 42L);
        when(loadNoticePort.findNoticeById(42L)).thenReturn(Optional.of(notice));
    }

    @Test
    @DisplayName("새 공지 알림에 저장된 공지 ID의 상세 딥링크를 포함한다")
    void 생성_알림_딥링크_포함() {
        // Given
        Notice notice = Notice.create("제목", "내용", AUTHOR_MEMBER_ID, true, false);
        ReflectionTestUtils.setField(notice, "id", 42L);
        when(saveNoticePort.save(any(Notice.class))).thenReturn(notice);
        when(getChallengerRoleUseCase.isCentralMemberInGisu(AUTHOR_MEMBER_ID, GISU_ID)).thenReturn(true);
        when(getGisuUseCase.getActiveGisuId()).thenReturn(GISU_ID);

        // When
        sut.createNotice(new CreateNoticeCommand(AUTHOR_MEMBER_ID, "제목", "내용", true, false,
            new NoticeTargetInfo(GISU_ID, null, null, List.of(), NoticeTab.CHALLENGER), null));

        // Then
        ArgumentCaptor<RequestFcmNotificationCommand> captor =
            ArgumentCaptor.forClass(RequestFcmNotificationCommand.class);
        verify(requestFcmNotificationUseCase).request(captor.capture());
        assertThat(captor.getValue().deepLink()).isEqualTo("umc://notice/42");
        assertThat(captor.getValue().recordHistory()).isTrue();
    }

    @ParameterizedTest
    @MethodSource("알림_확장_대상")
    @DisplayName("운영진·전체 기수 공지도 계산한 수신자에게 알림을 요청한다")
    void 확장_대상_알림_요청(NoticeTargetInfo targetInfo) {
        // Given
        when(getChallengerRoleUseCase.isSuperAdmin(AUTHOR_MEMBER_ID)).thenReturn(true);
        Notice notice = Notice.create("제목", "내용", AUTHOR_MEMBER_ID, true, false);
        ReflectionTestUtils.setField(notice, "id", 42L);
        when(saveNoticePort.save(any(Notice.class))).thenReturn(notice);
        when(noticeAudienceResolver.resolve(targetInfo)).thenReturn(List.of(70L));
        CreateNoticeCommand command = new CreateNoticeCommand(
            AUTHOR_MEMBER_ID, "제목", "내용", true, false, targetInfo, null);

        // When
        assertThat(sut.createNotice(command)).isEqualTo(42L);

        // Then
        ArgumentCaptor<RequestFcmNotificationCommand> captor =
            ArgumentCaptor.forClass(RequestFcmNotificationCommand.class);
        verify(requestFcmNotificationUseCase).request(captor.capture());
        assertThat(captor.getValue().memberIds()).containsExactly(70L);
        assertThat(captor.getValue().targetGisuId()).isNull();
        assertThat(captor.getValue().targetSchoolId()).isNull();
        assertThat(captor.getValue().targetParts()).isEmpty();
        verifyNoInteractions(getGisuUseCase);
    }

    @ParameterizedTest
    @MethodSource("알림_확장_대상")
    @DisplayName("운영진·전체 기수 공지도 알림을 끄면 공지와 대상을 저장한다")
    void 제한_대상_알림_없이_게시(NoticeTargetInfo targetInfo) {
        // Given
        when(getChallengerRoleUseCase.isSuperAdmin(AUTHOR_MEMBER_ID)).thenReturn(true);
        Notice notice = Notice.create("제목", "내용", AUTHOR_MEMBER_ID, false, false);
        ReflectionTestUtils.setField(notice, "id", 42L);
        when(saveNoticePort.save(any(Notice.class))).thenReturn(notice);

        // When
        Long noticeId = sut.createNotice(new CreateNoticeCommand(
            AUTHOR_MEMBER_ID, "제목", "내용", false, false, targetInfo, null));

        // Then
        assertThat(noticeId).isEqualTo(42L);
        ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
        verify(saveNoticePort).save(captor.capture());
        assertThat(captor.getValue().isShouldSendNotification()).isFalse();
        verify(saveNoticeTargetPort).save(any());
        verifyNoInteractions(requestFcmNotificationUseCase);
        verifyNoInteractions(getGisuUseCase);
    }

    @ParameterizedTest
    @MethodSource("잘못된_대상_조합")
    @DisplayName("잘못된 대상 조합은 관리자 권한을 평가하기 전에 거부한다")
    void 잘못된_대상은_관리자_권한으로도_우회하지_못한다(NoticeTargetInfo targetInfo) {
        // Given
        CreateNoticeCommand command = new CreateNoticeCommand(
            AUTHOR_MEMBER_ID, "제목", "내용", false, false, targetInfo, null);

        // When / Then
        assertThatThrownBy(() -> sut.createNotice(command))
            .isInstanceOf(NoticeDomainException.class)
            .extracting("baseCode")
            .isEqualTo(NoticeErrorCode.INVALID_TARGET_SETTING);
        verifyNoInteractions(getChallengerRoleUseCase, getGisuUseCase, saveNoticePort, saveNoticeTargetPort);
    }

    private static Stream<NoticeTargetInfo> 잘못된_대상_조합() {
        return Stream.of(
            new NoticeTargetInfo(null, null, null, List.of(ChallengerPart.WEB_PRODUCT_ENGINEER), NoticeTab.CHALLENGER),
            new NoticeTargetInfo(null, 3L, null, List.of(), NoticeTab.CHALLENGER),
            new NoticeTargetInfo(null, null, 5L, List.of(ChallengerPart.WEB_PRODUCT_ENGINEER), NoticeTab.CHALLENGER),
            new NoticeTargetInfo(GISU_ID, 3L, 5L, List.of(), NoticeTab.CHALLENGER),
            new NoticeTargetInfo(null, null, null, List.of(), NoticeTab.SCHOOL_CORE),
            new NoticeTargetInfo(GISU_ID, 3L, null, List.of(), NoticeTab.SCHOOL_CORE),
            new NoticeTargetInfo(GISU_ID, null, 5L, List.of(), NoticeTab.CENTRAL_MEMBER),
            new NoticeTargetInfo(GISU_ID, null, null, List.of(ChallengerPart.WEB_PRODUCT_ENGINEER), NoticeTab.SCHOOL_CORE)
        );
    }

    private static Stream<Arguments> 알림_확장_대상() {
        return Stream.of(
            Arguments.of(new NoticeTargetInfo(GISU_ID, null, null, List.of(), NoticeTab.CENTRAL_MEMBER)),
            Arguments.of(new NoticeTargetInfo(GISU_ID, null, null, List.of(), NoticeTab.SCHOOL_CORE)),
            Arguments.of(new NoticeTargetInfo(GISU_ID, null, null, List.of(), NoticeTab.SCHOOL_PART_LEADER)),
            Arguments.of(new NoticeTargetInfo(null, null, null, List.of(), NoticeTab.CHALLENGER)),
            Arguments.of(new NoticeTargetInfo(null, null, 3L, List.of(), NoticeTab.CHALLENGER))
        );
    }

    private CreateNoticeCommand createCommand(List<ChallengerPart> targetParts) {
        return new CreateNoticeCommand(
            AUTHOR_MEMBER_ID, "제목", "내용", false, false,
            new NoticeTargetInfo(GISU_ID, null, null, targetParts, NoticeTab.CHALLENGER), null
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {8, 10})
    void 과거_기수의_챌린저_파트_일곱_개를_그대로_저장한다(long generation) {
        List<ChallengerPart> parts = List.of(ChallengerPart.PLAN, ChallengerPart.DESIGN, ChallengerPart.WEB,
            ChallengerPart.ANDROID, ChallengerPart.IOS, ChallengerPart.NODEJS, ChallengerPart.SPRINGBOOT);
        when(getGisuUseCase.getById(GISU_ID)).thenReturn(new GisuInfo(GISU_ID, generation, null, null, false));
        when(getChallengerRoleUseCase.isSuperAdmin(AUTHOR_MEMBER_ID)).thenReturn(true);
        when(saveNoticePort.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        sut.createNotice(createCommand(parts));

        ArgumentCaptor<NoticeTarget> target = ArgumentCaptor.forClass(NoticeTarget.class);
        verify(saveNoticeTargetPort).save(target.capture());
        assertThat(target.getValue().getTargetChallengerPart()).containsExactlyElementsOf(parts);
    }

    @Test
    void 십일기에는_레거시_파트를_거부한다() {
        when(getGisuUseCase.getById(GISU_ID)).thenReturn(new GisuInfo(GISU_ID, 11L, null, null, false));
        CreateNoticeCommand command = createCommand(List.of(ChallengerPart.SPRINGBOOT));

        assertThatThrownBy(() -> sut.createNotice(command))
            .isInstanceOf(NoticeDomainException.class)
            .extracting("baseCode")
            .isEqualTo(NoticeErrorCode.INVALID_TARGET_PART);

        // 검증 단계에서 즉시 차단되어 저장까지 도달하지 않는다.
        verifyNoInteractions(saveNoticePort);
    }

    @ParameterizedTest
    @MethodSource("허용하지_않는_레거시_대상")
    void 레거시_파트는_특정_기수_챌린저의_당시_파트_조합만_허용한다(NoticeTargetInfo target) {
        CreateNoticeCommand command = new CreateNoticeCommand(AUTHOR_MEMBER_ID, "제목", "내용", false, false, target, null);

        assertThatThrownBy(() -> sut.createNotice(command))
            .isInstanceOf(NoticeDomainException.class)
            .extracting("baseCode")
            .isEqualTo(NoticeErrorCode.INVALID_TARGET_PART);

        verifyNoInteractions(saveNoticePort);
    }

    private static Stream<NoticeTargetInfo> 허용하지_않는_레거시_대상() {
        return Stream.of(
            new NoticeTargetInfo(GISU_ID, null, null, List.of(ChallengerPart.ADMIN), NoticeTab.CHALLENGER),
            new NoticeTargetInfo(null, null, null, List.of(ChallengerPart.IOS), NoticeTab.CHALLENGER),
            new NoticeTargetInfo(GISU_ID, null, 3L, List.of(ChallengerPart.IOS), NoticeTab.SCHOOL_PART_LEADER),
            new NoticeTargetInfo(GISU_ID, null, null,
                List.of(ChallengerPart.WEB_PRODUCT_ENGINEER, ChallengerPart.SPRINGBOOT), NoticeTab.CHALLENGER)
        );
    }

    @Test
    @DisplayName("대상 파트가 비어 있으면(전체 대상) 파트 검증을 통과한다")
    void 대상_파트_없음_통과() {
        CreateNoticeCommand command = createCommand(List.of());

        // 파트 검증은 통과하고, 이후 권한 검증(NO_WRITE_PERMISSION)에서 걸린다 → INVALID_TARGET_PART가 아니어야 한다.
        assertThatThrownBy(() -> sut.createNotice(command))
            .isInstanceOf(NoticeDomainException.class)
            .extracting("baseCode")
            .isNotEqualTo(NoticeErrorCode.INVALID_TARGET_PART);
    }

    @Test
    @DisplayName("선택 가능한 파트만 지정하면 파트 검증을 통과한다")
    void 선택가능_파트_통과() {
        CreateNoticeCommand command = createCommand(List.of(ChallengerPart.WEB_PRODUCT_ENGINEER));

        // 파트 검증은 통과하고, 이후 권한 검증에서 걸린다 → INVALID_TARGET_PART가 아니어야 한다.
        assertThatThrownBy(() -> sut.createNotice(command))
            .isInstanceOf(NoticeDomainException.class)
            .extracting("baseCode")
            .isNotEqualTo(NoticeErrorCode.INVALID_TARGET_PART);
    }

    @ParameterizedTest
    @EnumSource(UpmsNoticeType.class)
    @NullSource
    @DisplayName("공지 생성 시 UPMS 유형을 저장할 공지에 반영한다")
    void upms_공지_생성_시_유형_반영(UpmsNoticeType type) {
        // Given
        when(getChallengerRoleUseCase.isSuperAdmin(AUTHOR_MEMBER_ID)).thenReturn(true);
        when(saveNoticePort.save(any(Notice.class))).thenAnswer(invocation -> {
            Notice notice = invocation.getArgument(0);
            ReflectionTestUtils.setField(notice, "id", 42L);
            return notice;
        });
        CreateNoticeCommand command = new CreateNoticeCommand(
            AUTHOR_MEMBER_ID, "제목", "내용", false, false,
            new NoticeTargetInfo(GISU_ID, null, null, List.of(), NoticeTab.CHALLENGER), type);

        // When
        Long noticeId = sut.createNotice(command);

        // Then
        ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
        verify(saveNoticePort).save(captor.capture());
        assertThat(noticeId).isEqualTo(42L);
        assertThat(captor.getValue().getUpmsNoticeType()).isEqualTo(type);
        verify(saveNoticeTargetPort).save(any());
        verifyNoInteractions(requestFcmNotificationUseCase);
    }

    @ParameterizedTest
    @EnumSource(UpmsNoticeType.class)
    @NullSource
    @DisplayName("공지 제목과 본문을 수정해도 기존 UPMS 유형은 유지한다")
    void upms_공지_수정_시_유형_유지(UpmsNoticeType type) {
        // Given
        Notice notice = Notice.create("제목", "내용", AUTHOR_MEMBER_ID, false, false, type);
        when(loadNoticePort.findNoticeById(42L)).thenReturn(Optional.of(notice));

        // When
        sut.updateNoticeTitleOrContent(new UpdateNoticeCommand(AUTHOR_MEMBER_ID, 42L, "수정 제목", "수정 내용", true));

        // Then
        assertThat(notice.getTitle()).isEqualTo("수정 제목");
        assertThat(notice.getContent()).isEqualTo("수정 내용");
        assertThat(notice.isMustRead()).isTrue();
        assertThat(notice.getUpmsNoticeType()).isEqualTo(type);
    }
}
