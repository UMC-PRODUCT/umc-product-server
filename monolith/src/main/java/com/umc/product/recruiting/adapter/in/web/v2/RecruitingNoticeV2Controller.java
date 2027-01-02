package com.umc.product.recruiting.adapter.in.web.v2;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.global.security.annotation.Public;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingApplicationFormV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingClosedNoticesV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingNoticeDetailV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingOpenNoticeV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingPublicNoticesV2Response;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationFormV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingNoticeV2UseCase;
import com.umc.product.recruiting.application.port.in.query.ListPublicRecruitingNoticesV2UseCase;
import com.umc.product.recruiting.domain.RecruitingNoticeStatus;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v2/recruiting/notices")
@RequiredArgsConstructor
@Tag(name = "Recruiting V2 | 모집 공고", description = "로그인한 지원자가 자기 학교의 모집 공고를 조회합니다. 로그인하지 않은 사람은 전체 학교 공고 목록만 봅니다.")
public class RecruitingNoticeV2Controller {

    private final GetRecruitingNoticeV2UseCase getRecruitingNoticeV2UseCase;
    private final GetRecruitingApplicationFormV2UseCase getApplicationFormV2UseCase;
    private final ListPublicRecruitingNoticesV2UseCase listPublicNoticesUseCase;
    private final Clock clock;

    @GetMapping("/open")
    @Operation(
        operationId = "RECRUITING-NOTICE-201",
        summary = "진행 중인 모집 공고 조회",
        description = """
            로그인한 회원의 학교가 오늘 날짜의 기수에 올린 공고 중 지금 서류를 접수하는 공고 하나를 조회합니다.

            - 접수 시작 전 공고는 보이지 않습니다.
            - 진행 중인 공고가 없으면 `notice`가 `null`입니다.
            - 기수 사이 공백기면 `generation`도 `null`입니다.

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 진행 중인 공고가 있음 | 200 | - |
            | 진행 중인 공고가 없음 | 200 (`notice: null`) | - |
            | 회원에게 학교가 없음 | 400 | `MEMBER-0009` |
            | 로그인하지 않음 | 401 | `SECURITY-0001` 등 인증 오류 |
            """
    )
    public RecruitingOpenNoticeV2Response getOpenNotice(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal
    ) {
        return RecruitingOpenNoticeV2Response.from(
            getRecruitingNoticeV2UseCase.getOpenNotice(memberPrincipal.getMemberId())
        );
    }

    @GetMapping("/closed")
    @Operation(
        operationId = "RECRUITING-NOTICE-202",
        summary = "마감된 모집 공고 목록 조회",
        description = """
            로그인한 회원의 학교가 오늘 날짜의 기수에 올린 공고 중 마감된 공고 목록을 조회합니다.

            - 정규 모집 → 추가 모집 1차 → 2차 순으로 정렬합니다.
            - 초안은 제외합니다.
            - 마감된 공고가 없으면 `notices`가 빈 배열입니다.
            - 기수 사이 공백기면 `generation`도 `null`입니다.

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 마감된 공고가 있음 | 200 | - |
            | 마감된 공고가 없음 | 200 (`notices: []`) | - |
            | 회원에게 학교가 없음 | 400 | `MEMBER-0009` |
            | 로그인하지 않음 | 401 | `SECURITY-0001` 등 인증 오류 |
            """
    )
    public RecruitingClosedNoticesV2Response getClosedNotices(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal
    ) {
        return RecruitingClosedNoticesV2Response.from(
            getRecruitingNoticeV2UseCase.getClosedNotices(memberPrincipal.getMemberId())
        );
    }

    @Public
    @SecurityRequirements
    @GetMapping("/public")
    @Operation(
        operationId = "RECRUITING-NOTICE-205",
        summary = "비로그인 모집 공고 목록 조회",
        description = """
            로그인하지 않은 사람에게 오늘 날짜 기수의 전체 학교 공고를 6개씩 보여 줍니다. 토큰이 없어도 됩니다.

            - `status=OPEN`은 학교마다 `/notices/open`이 고르는 진행 중 공고 1건을 서류 마감이 가까운 순으로 보여 줍니다.
            - `status=CLOSED`는 `/notices/closed`와 같은 마감 공고(초안 제외)를 서류 마감이 최근인 순으로 보여 줍니다.
            - 같은 마감 시각이면 공고 ID 순입니다. 정규 모집과 추가 모집을 모두 담습니다.
            - 공고 상세는 없습니다. 카드를 누르면 로그인을 안내합니다.
            - `page`는 1부터입니다. 범위를 넘으면 가장 가까운 페이지(1 또는 마지막)를 돌려주고, 실제 페이지를 `page`에 담습니다.
            - 기수 사이 공백기면 `generation`이 `null`이고 `notices`가 빈 배열입니다.
            - 숫자(`generation`·`page`·`totalPages`·`noticeId`)는 공통 규칙대로 JSON 문자열입니다(예: `"page": "1"`).

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 공고가 있음 | 200 | - |
            | 공고가 없음 | 200 (`notices: []`, `page: "1"`, `totalPages: "0"`) | - |
            | 범위를 넘는 `page`(0, 음수, 마지막보다 큼) | 200 (가장 가까운 페이지) | - |
            | `status`가 없거나 `OPEN`·`CLOSED`가 아님, `page`가 정수가 아님 | 400 | `COMMON-400` |
            | 학교 로고 열람 주소를 만들지 못함 | 500 | `STORAGE-0009` |
            """
    )
    public RecruitingPublicNoticesV2Response listPublicNotices(
        @Parameter(description = "OPEN(진행 중) 또는 CLOSED(마감)", required = true) @RequestParam RecruitingNoticeStatus status,
        @Parameter(description = "페이지(1부터)") @RequestParam(defaultValue = "1") int page
    ) {
        return RecruitingPublicNoticesV2Response.from(listPublicNoticesUseCase.listPublicNotices(status, page));
    }

    @GetMapping("/{noticeId}")
    @Operation(
        operationId = "RECRUITING-NOTICE-203",
        summary = "모집 공고 본문 조회",
        description = """
            로그인한 회원의 학교가 오늘 날짜의 기수에 올린 공고 본문을 조회합니다.

            - 공고 ID는 회차 ID입니다.
            - 진행 중·마감 탭에 보이는 공고만 볼 수 있습니다.
            - 진행 중 공고는 `/notices/open`이 보여주는 공고뿐입니다.

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 진행 중·마감 탭에 보이는 공고 | 200 | - |
            | 탭에 보이지 않는 공고 | 404 | `RECRUITING-0002` |
            | 회원에게 학교가 없음 | 400 | `MEMBER-0009` |
            | 로그인하지 않음 | 401 | `SECURITY-0001` 등 인증 오류 |

            탭에 보이지 않는 공고는 다른 학교·지난 기수·기수 사이 공백기·초안·접수 시작 전 공고,
            `/notices/open`이 고르지 않은 진행 중 공고, 없는 공고입니다. 존재 여부를 숨기려고 사유를 나누지 않습니다.
            """
    )
    public RecruitingNoticeDetailV2Response getNotice(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable Long noticeId
    ) {
        return RecruitingNoticeDetailV2Response.from(
            getRecruitingNoticeV2UseCase.getNotice(memberPrincipal.getMemberId(), noticeId)
        );
    }

    @GetMapping("/{noticeId}/application-form")
    @Operation(
        operationId = "RECRUITING-NOTICE-204",
        summary = "지원서 양식 조회",
        description = """
            로그인한 회원이 지금 지원할 수 있는 내 학교 공고의 지원서 양식을 조회합니다.

            - 공고 ID는 회차 ID입니다.
            - 섹션은 공통 섹션과 모든 파트의 섹션을 줍니다.
            - 면접 가능 시간 칸(면접 기간 날짜별 09:00~20:00, 30분)을 함께 줍니다.

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 서류 접수 중인 공고 | 200 | - |
            | 탭에 보이지 않는 공고, 다른 학교 공고 | 404 | `RECRUITING-0002` |
            | 마감된 공고 | 409 | `RECRUITING-0332` |
            | 회원에게 학교가 없음 | 400 | `MEMBER-0009` |
            | 로그인하지 않음 | 401 | `SECURITY-0001` 등 인증 오류 |
            """
    )
    public RecruitingApplicationFormV2Response getApplicationForm(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable Long noticeId
    ) {
        return RecruitingApplicationFormV2Response.from(
            getApplicationFormV2UseCase.getApplicationForm(memberPrincipal.getMemberId(), noticeId),
            clock.instant().truncatedTo(ChronoUnit.MILLIS)
        );
    }
}
