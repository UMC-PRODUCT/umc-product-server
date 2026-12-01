package com.umc.product.notice.adapter.in.web.swagger;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import com.umc.product.global.response.CursorResponse;
import com.umc.product.global.response.PageResponse;
import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.notice.adapter.in.web.dto.request.GetNoticeStatusRequest;
import com.umc.product.notice.adapter.in.web.dto.response.query.GetNoticeDetailResponse;
import com.umc.product.notice.adapter.in.web.dto.response.query.GetNoticeReadStatusResponse;
import com.umc.product.notice.adapter.in.web.dto.response.query.GetNoticeStaticsResponse;
import com.umc.product.notice.adapter.in.web.dto.response.query.GetNoticeSummaryResponse;
import com.umc.product.notice.domain.NoticeClassification;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "Notice | 공지사항 Query", description = "")
public interface NoticeQueryApi {

    @Operation(
        operationId = "NOTICE-001",
        summary = "공지사항 전체 조회",
        description = """
            `noticeTab` 값으로 챌린저 공지(`CHALLENGER`)와 운영진 공지(`CHALLENGER` 외)를 구분
            CHALLENGER 공지는 운영진 공지가 아닌 일반공지를 의미함. 운영진 공지가 아닌 이상 `noticeTab`은 항상 `CHALLENGER`로 고정되어야 함.
            운영진 공지를 조회할 때에는 조회자의 ROLE에 따라 CENTRAL_MEMBER, SCHOOL_CORE, SCHOOL_PART_LEADER 중 하나로 요청합니다.
            이 값에 따라 조회 가능한 공지의 범위가 달라집니다.
            - CHALLENGER -> 챌린저 공지
            - CENTRAL_MEMBER -> 중앙운영사무국 공지
            - SCHOOL_CORE -> 학교회장단 공지
            - SCHOOL_PART_LEADER -> 파트장 공지

            `challengerRoleId`를 지정하면 본인에게 부여된 활성 기수의 해당 직책을 기준으로 조회합니다.
            직책 ID를 생략하면 기존처럼 조회 기수에서 보유한 직책을 적용하며, SUPER_ADMIN은 기수에 관계없이 조회할 수 있습니다.
            다른 회원의 직책이나 만료된 직책 ID를 지정하면 403을 반환합니다.
            직책을 지정한 경우 운영진 공지는 활성 기수만 조회할 수 있습니다. 챌린저 공지는 총괄·부총괄 직책으로 다른 기수도 조회할 수 있습니다.
            조회 직책보다 상위 운영진 탭을 요청하면 403을 반환합니다.


            ### 조회 범위

            - `chapterId`, `schoolId`, `part`를 모두 생략하면 'UMC 전체'로 조회하며,
              조회자의 권한 내 전체·지부·학교 공지를 함께 반환합니다. 일반 챌린저는 본인 파트 기준을 유지합니다.
            - 챌린저 공지에 `part`를 지정하면 본인이 열람할 수 있는 공지 중 해당 파트를 대상으로 한 공지만 반환합니다.
            - 운영진 공지에서도 학교 필터를 생략하면 열람 가능한 중앙·학교 운영진 공지를 함께 반환합니다.
            - 교내 파트장과 기타 교내 운영진은 본인 학교의 `SCHOOL_PART_LEADER` 대상 운영진 공지를 담당 파트와 무관하게 열람합니다.
              `part`를 지정하면 선택한 파트 필터를 적용하며, 중앙 발신 운영진 공지의 기존 파트 처리 방식은 유지합니다.
            - 지부장은 같은 기수의 모든 지부 대상 챌린저 공지를 파트와 무관하게 열람할 수 있습니다.
              학교 전용 챌린저 공지는 담당 지부 소속 학교만 열람할 수 있습니다.
              운영진 공지는 학교를 지정하지 않은 중앙 발신 공지만 열람할 수 있습니다.
              `SCHOOL_CORE`와 `SCHOOL_PART_LEADER` 대상 공지는 열람 가능하며, `CENTRAL_MEMBER` 대상은 열람할 수 없습니다.
              학교 운영진 공지 조회 요청은 403을 반환합니다.
            - 운영진 공지는 `gisuId`가 필수이며 `chapterId`는 지정할 수 없습니다.

            ### 작성자 표시

            `author`는 작성자의 `memberId`, `name`, `nickname`과 현재 활성 기수의
            `gisuId`, `roleType`, `roleName`, `organizationType`, `organizationId`, `organizationName`을 반환합니다.
            역할이 여러 개이면 가장 높은 직책을 표시합니다. 활성 기수의 역할이 없으면 역할·소속은 null입니다.
            기존 `authorMemberId`, `authorName`, `authorNickname`, `authorChallengerId`는 유지합니다.

            ### 첨부 배지 정보

            각 공지 항목은 다음 첨부 존재 여부를 반환합니다. 첨부가 없으면 false입니다.
            - `hasImages`: 이미지 첨부 존재 여부
            - `hasLinks`: 링크 첨부 존재 여부
            - `hasVote`: 투표 첨부 존재 여부. 투표 시작 전이나 종료 후에도 첨부가 있으면 true입니다.

            ### UPMS 공지 유형

            - 선택 쿼리 파라미터 `upmsNoticeType`은 `TEAM_MATCHING` 또는 `PROJECT_SETTING`을 받습니다.
            - 지정하면 기존 대상·권한 조건에 맞는 공지 중 해당 유형만 조회합니다.
            - 생략하면 기존처럼 대상·권한 조건에 맞는 일반 공지와 UPMS 공지를 함께 조회합니다.
            - 유형 조건은 목록과 전체 개수 집계에 동일하게 적용되며, 응답 형식은 기존과 동일합니다.
            - 허용되지 않은 유형은 400을 반환합니다.
            """
    )
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "조회 성공"
        ),
        @ApiResponse(
            responseCode = "400",
            description = "잘못된 조회 조건 또는 UPMS 공지 유형"
        ),
        @ApiResponse(
            responseCode = "403",
            description = "보유하지 않은 운영진 역할 요청"
        )
    })
    PageResponse<GetNoticeSummaryResponse> getAllNotices(
        @ParameterObject @Valid NoticeClassification classification,

        @Parameter(description = "선택한 직책 ID. GET /api/v2/member/me의 challengerRoles[].id")
        @RequestParam(required = false) Long challengerRoleId,

        @Parameter(description = "페이징 정보. page=페이지 번호(0부터), size=페이지 크기, sort=정렬 기준(기본: createdAt,DESC)")
        @PageableDefault(size = 10, page = 0, sort = "createdAt", direction = Sort.Direction.DESC)
        Pageable pageable,

        @CurrentMember MemberPrincipal memberPrincipal
    );

    @Operation(
        operationId = "NOTICE-002",
        summary = "공지사항 검색",
        description = """
            키워드로 공지사항을 검색합니다. 제목과 내용에서 검색합니다.

            `noticeTab`, `challengerRoleId` 및 조직·파트 필터는 전체 조회와 동일하게 적용됩니다.

            'UMC 전체' 조회 범위와 `author`의 활성 기수 최상위 역할·소속 표시도 목록 조회와 동일합니다.

            ### 첨부 배지 정보

            각 공지 항목은 목록 조회와 동일한 첨부 존재 여부를 반환합니다. 첨부가 없으면 false입니다.
            - `hasImages`: 이미지 첨부 존재 여부
            - `hasLinks`: 링크 첨부 존재 여부
            - `hasVote`: 투표 첨부 존재 여부. 투표 시작 전이나 종료 후에도 첨부가 있으면 true입니다.

            ### UPMS 공지 유형

            선택 쿼리 파라미터 `upmsNoticeType`에 `TEAM_MATCHING` 또는 `PROJECT_SETTING`을 지정하면
            기존 검색어·대상·권한 조건에 유형 조건을 추가합니다. 생략하면 일반 공지와 UPMS 공지를 함께 검색합니다.
            유형 조건은 검색 결과와 전체 개수 집계에 동일하게 적용되며, 허용되지 않은 유형은 400을 반환합니다.
            응답 형식은 기존과 동일합니다.
            """
    )
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "검색 성공"
        ),
        @ApiResponse(
            responseCode = "400",
            description = "잘못된 조회 조건 또는 UPMS 공지 유형"
        ),
        @ApiResponse(
            responseCode = "403",
            description = "보유하지 않은 운영진 역할 요청"
        )
    })
    PageResponse<GetNoticeSummaryResponse> searchNotices(
        @Parameter(description = "검색 키워드. 공지 제목/내용에서 검색", required = true, example = "erica")
        @RequestParam String keyword,

        @ParameterObject @Valid NoticeClassification classification,

        @Parameter(description = "선택한 직책 ID. GET /api/v2/member/me의 challengerRoles[].id")
        @RequestParam(required = false) Long challengerRoleId,

        @Parameter(description = "페이징 정보. page=페이지 번호(0부터), size=페이지 크기")
        @PageableDefault(size = 10, page = 0, sort = "createdAt", direction = Sort.Direction.DESC)
        Pageable pageable,

        @CurrentMember MemberPrincipal memberPrincipal
    );

    @Operation(
        operationId = "NOTICE-003",
        summary = "공지사항 상세 조회",
        description = """
            특정 공지사항의 상세 정보를 조회합니다. READ 권한이 없으면 403을 반환합니다.
            교내 파트장과 기타 교내 운영진은 본인 기수·학교의 `SCHOOL_PART_LEADER` 대상 운영진 공지를 담당 파트와 무관하게 열람합니다.

            `shouldNotify`는 공지 생성 시 선택한 알림 발송 설정입니다.

            ### 수정 일시

            - `updatedAt`: 공지 수정 일시. ISO 8601 UTC 형식으로 반환합니다.
            - 제목·본문·필독 여부가 변경되거나 이미지·링크·투표 추가·교체·삭제가 처리되면 갱신합니다.
            - 상세 조회와 조회수 증가는 수정 일시를 변경하지 않습니다.

            ### 작성자 표시

            `author`는 목록과 동일하게 작성자의 이름·닉네임 및 현재 활성 기수의 최상위 역할·소속을 반환합니다.
            활성 기수의 역할이 없으면 역할·소속은 null입니다.
            """
    )
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "조회 성공"
        ),
        @ApiResponse(
            responseCode = "403",
            description = "조회 권한 없음"
        ),
        @ApiResponse(
            responseCode = "404",
            description = "공지사항을 찾을 수 없음"
        )
    })
    GetNoticeDetailResponse getNotice(
        @Parameter(description = "공지사항 ID", required = true, example = "1")
        @PathVariable Long noticeId,
        @CurrentMember MemberPrincipal memberPrincipal
    );

    @Operation(
        operationId = "NOTICE-004",
        summary = "공지사항 읽음 통계 조회",
        description = """
            공지 작성자 또는 해당 공지의 관리 권한이 있는 회원이 전체 대상자 수, 읽은 수, 안 읽은 수를 조회합니다.
            공지를 열람할 수 있고 읽음을 등록할 수 있는 회원을 한 명씩 집계합니다.
            대상 기수 이력(없으면 가장 최근 등록한 챌린저 이력)이 탈부·제명 상태인 회원은 제외합니다.
            운영진 공지는 대상 역할과 소속을 반영하며, 읽음·미확인 명단에도 같은 기준을 적용합니다.
            """
    )
    GetNoticeStaticsResponse getNoticeReadStatics(
        @Parameter(description = "공지사항 ID", required = true, example = "1")
        @PathVariable Long noticeId
    );

    @Operation(
        operationId = "NOTICE-005",
        summary = "공지사항 읽음 현황 상세 조회",
        description = """
            공지 작성자 또는 해당 공지의 관리 권한이 있는 회원이 읽음·미확인 명단을 커서 기반으로 조회합니다.
            명단은 읽음 통계(NOTICE-004)와 같은 대상에 아래 필터를 적용합니다.
            수강 파트나 학교·지부 정보가 없는 경우 해당 표시 문자열은 비어 있습니다.

            - `status=READ` → 읽은 사람 목록
            - `status=UNREAD` → 안 읽은 사람 목록
            - `filterType`으로 지부/학교별 필터링 가능
            """
    )
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "조회 성공"
        )
    })
    CursorResponse<GetNoticeReadStatusResponse> getNoticeReadStatus(
        @Parameter(description = "공지사항 ID", required = true, example = "1")
        @PathVariable Long noticeId,

        @ParameterObject @Valid GetNoticeStatusRequest request
    );
}
