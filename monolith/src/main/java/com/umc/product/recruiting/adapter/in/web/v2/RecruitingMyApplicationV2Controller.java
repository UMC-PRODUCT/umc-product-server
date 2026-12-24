package com.umc.product.recruiting.adapter.in.web.v2;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingAppliedNoticeV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingMyApplicationsV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingSubmittedAnswersV2Response;
import com.umc.product.recruiting.application.port.in.query.GetMyRecruitingApplicationAnswersV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetMyRecruitingApplicationV2UseCase;
import com.umc.product.recruiting.application.port.in.query.ListMyRecruitingApplicationsV2UseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v2/recruiting/applications")
@RequiredArgsConstructor
@Tag(name = "Recruiting V2 | 내 지원서", description = "로그인한 지원자가 제출한 지원서와 답변을 봅니다.")
public class RecruitingMyApplicationV2Controller {

    private final ListMyRecruitingApplicationsV2UseCase listMyApplicationsUseCase;
    private final GetMyRecruitingApplicationV2UseCase getMyApplicationUseCase;
    private final GetMyRecruitingApplicationAnswersV2UseCase getMyApplicationAnswersUseCase;

    @GetMapping
    @Operation(
        operationId = "RECRUITING-APPLICATION-203",
        summary = "내 지원서 목록 조회",
        description = """
            로그인한 회원이 제출한 지원서를 제출 최신순으로 조회합니다.

            - 기수·학교와 상관없이 내가 제출한 지원서를 모두 담습니다. v1로 낸 지원서, 지난 기수, 전학 전 학교 지원서도 들어갑니다.
            - 작성 중·철회 지원서와 지워진 회차의 지원서는 뺍니다.
            - 학교는 지원한 회차의 학교입니다. 회원의 지금 학교, 학교의 기수 참여·지부 배정과 상관없습니다.
            - 결과(`result`)는 `PENDING`(발표 전) · `DOCUMENT_PASSED`(서류합격) · `ACCEPTED`(합격) · `REJECTED`(불합격)입니다. 판정은 그 결과의 발표 시각 전까지 숨기고, 최종 판정은 최종 발표 전까지 서류합격으로만 보입니다(아래 표). 모르는 값은 `PENDING`처럼 보여 주세요.
            - 공고 칩(`noticeStatus`)은 공고 탭의 마감 판정과 같습니다.
            - 정렬은 제출 시각 내림차순, 같으면 지원서 ID 내림차순, 제출 시각이 없으면 맨 뒤입니다.

            | 운영진 판정 | 서류 발표 전 | 서류 발표 뒤 ~ 최종 발표 전 | 최종 발표 뒤 |
            |---|---|---|---|
            | 판정 전 | `PENDING` | `PENDING` | `PENDING` |
            | 서류 불합격 | `PENDING` | `REJECTED` | `REJECTED` |
            | 서류 통과(면접 배정 · 면접 생략) | `PENDING` | `DOCUMENT_PASSED` | `DOCUMENT_PASSED` |
            | 최종 불합격 | `PENDING` | `DOCUMENT_PASSED` | `REJECTED` |
            | 최종 합격 | `PENDING` | `DOCUMENT_PASSED` | `ACCEPTED` |

            발표 시각 정각부터 발표 뒤입니다. 발표 시각이 비어 있는 회차는 그 결과를 계속 숨깁니다.

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 제출한 지원서가 있음 | 200 | - |
            | 제출한 지원서가 없음 | 200 (`applications: []`) | - |
            | 지원한 학교 자체가 지워짐 | 200 (`notice.schoolName`·`notice.schoolLogoImageUrl` null) | - |
            | 학교 로고 열람 주소를 만들지 못함 | 500 | `STORAGE-0009` |
            | 로그인하지 않음 | 401 | `SECURITY-0001` 등 인증 오류 |
            """
    )
    public RecruitingMyApplicationsV2Response listMyApplications(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal
    ) {
        return RecruitingMyApplicationsV2Response.from(
            listMyApplicationsUseCase.listMyApplications(memberPrincipal.getMemberId())
        );
    }

    @GetMapping("/{applicationId}")
    @Operation(
        operationId = "RECRUITING-APPLICATION-204",
        summary = "지원한 공고 상세 조회",
        description = """
            내 지원서 하나의 지원 파트·결과와 지원한 공고 본문을 조회합니다.

            - 공고가 지금 진행 중·마감 탭에 보이지 않아도(지난 기수, 전학 전 학교, 고르지 않은 진행 중 공고) 조회합니다.
            - 공고 본문(`notice`)은 공고 본문 조회와 같은 모양이고 값은 지금 회차 값입니다.
            - 지원 파트(`appliedTrack`)는 1지망이고, 합격 파트는 주지 않습니다.
            - 결과(`result`)는 내 지원서 목록과 같은 값과 규칙입니다(`PENDING` · `DOCUMENT_PASSED` · `ACCEPTED` · `REJECTED`).
            - 없는 지원서와 남의 지원서를 구분하지 않고 같은 404로 응답합니다.

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 내 지원서 | 200 | - |
            | 지원한 학교 자체가 지워짐 | 200 (`notice.schoolName`·`notice.schoolLogoImageUrl` null) | - |
            | 없는·남의·작성 중·철회·지워진 회차의 지원서 | 404 | `RECRUITING-0004` |
            | `applicationId`가 정수가 아님 | 400 | `COMMON-400` |
            | 학교 로고 열람 주소를 만들지 못함 | 500 | `STORAGE-0009` |
            | 로그인하지 않음 | 401 | `SECURITY-0001` 등 인증 오류 |
            """
    )
    public RecruitingAppliedNoticeV2Response getMyApplication(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable Long applicationId
    ) {
        return RecruitingAppliedNoticeV2Response.from(
            getMyApplicationUseCase.getMyApplication(memberPrincipal.getMemberId(), applicationId)
        );
    }

    @GetMapping("/{applicationId}/answers")
    @Operation(
        operationId = "RECRUITING-APPLICATION-205",
        summary = "제출한 답변 조회",
        description = """
            내 지원서에 제출한 답변을 지원서 양식 조회와 같은 섹션·문항 모양으로 조회합니다.

            - 섹션은 공통 섹션과 지원한 파트(v1 지원서는 1·2지망)의 섹션만 줍니다.
            - 문항은 지금 활성 문항이 아니라 내가 답한 문항입니다. 비워 둔 선택 문항도 빈 답으로 보입니다.
            - 지워진 선택지는 답할 때의 내용과 `optionId: null`로, 제출 뒤 지운 첨부 파일은 `deleted: true`(이름·주소 null)로 줍니다.
            - 면접 칸(`interviewSlots`)은 지금 회차 기준이고, 고른 시각(`answer.times`)은 칸 밖이어도 모두 줍니다.
            - 첨부 파일 주소는 60분 동안 쓸 수 있습니다.

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 내 지원서 | 200 | - |
            | 지원한 학교 자체가 지워짐 | 200 (`schoolName`·`schoolLogoImageUrl` null) | - |
            | 없는·남의·작성 중·철회·지워진 회차의 지원서 | 404 | `RECRUITING-0004` |
            | 지원서에 연결된 form 응답이 없거나 이 지원서 것이 아님 | 404 | `RECRUITING-0004` |
            | `applicationId`가 정수가 아님 | 400 | `COMMON-400` |
            | 첨부 파일·학교 로고 열람 주소를 만들지 못함 | 500 | `STORAGE-0009` |
            | 로그인하지 않음 | 401 | `SECURITY-0001` 등 인증 오류 |
            """
    )
    public RecruitingSubmittedAnswersV2Response getMyApplicationAnswers(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable Long applicationId
    ) {
        return RecruitingSubmittedAnswersV2Response.from(
            getMyApplicationAnswersUseCase.getMyApplicationAnswers(memberPrincipal.getMemberId(), applicationId)
        );
    }
}
