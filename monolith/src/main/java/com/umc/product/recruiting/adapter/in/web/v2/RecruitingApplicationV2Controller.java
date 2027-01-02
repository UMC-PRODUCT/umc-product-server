package com.umc.product.recruiting.adapter.in.web.v2;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.PrepareRecruitingPortfolioUploadV2Request;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.SubmitRecruitingApplicationV2Request;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingApplicationEligibilityV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingApplicationSubmittedV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingPortfolioUploadConfirmationV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingPortfolioUploadV2Response;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingPortfolioUploadV2UseCase;
import com.umc.product.recruiting.application.port.in.command.SubmitRecruitingApplicationV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationEligibilityUseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v2/recruiting/applications")
@RequiredArgsConstructor
@Tag(
    name = "Recruiting V2 | 지원하기",
    description = "로그인한 지원자가 자기 학교의 모집 공고에 지원합니다. 포트폴리오 PDF는 업로드 준비 → 업로드 URL로 PUT → 업로드 완료 뒤 제출에 첨부합니다."
)
public class RecruitingApplicationV2Controller {

    private final GetRecruitingApplicationEligibilityUseCase getEligibilityUseCase;
    private final SubmitRecruitingApplicationV2UseCase submitApplicationUseCase;
    private final ManageRecruitingPortfolioUploadV2UseCase portfolioUploadUseCase;
    private final RecruitingSubmissionFailureRecorder failureRecorder;
    private final Clock clock;

    @GetMapping("/eligibility")
    @Operation(
        operationId = "RECRUITING-APPLICATION-201",
        summary = "공고 지원 가능 여부 조회",
        description = """
            로그인한 회원이 공고에 지금 지원할 수 있는지와 지원할 수 없는 사유를 모두 조회합니다.

            - 공고 ID는 회차 ID입니다.
            - 다른 학교 공고는 404가 아니라 `NOT_MY_SCHOOL` 사유로 응답합니다.
            - 한 기수에는 한 번만 지원합니다. 같은 기수 다른 회차(추가 모집 포함)에 제출한 지원서가 있으면 결과(진행 중·불합격·합격)와 상관없이 `ACTIVE_IN_GISU` 사유입니다.
            - 사유별 판정 순서와 제출 때 나는 오류 코드는 응답 `reasons` 설명에 있습니다.

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 지금 지원할 수 있음 | 200 (`canApply: true`, `reasons: []`) | - |
            | 지원할 수 없음 | 200 (`canApply: false`, `reasons`에 사유) | - |
            | 진행 중·마감 탭에 보이지 않는 공고 | 404 | `RECRUITING-0002` |
            | 회원에게 학교가 없음 | 400 | `MEMBER-0009` |
            | 로그인하지 않음 | 401 | `SECURITY-0001` 등 인증 오류 |
            """
    )
    public RecruitingApplicationEligibilityV2Response getEligibility(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @RequestParam Long noticeId
    ) {
        return RecruitingApplicationEligibilityV2Response.from(
            getEligibilityUseCase.getEligibility(memberPrincipal.getMemberId(), noticeId),
            clock.instant().truncatedTo(ChronoUnit.MILLIS)
        );
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
        operationId = "RECRUITING-APPLICATION-202",
        summary = "지원서 제출",
        description = """
            로그인한 회원이 내 학교 공고에 지원서를 한 번에 제출합니다.

            - 임시저장은 없습니다.
            - 지원서 이메일은 회원 계정 이메일이고, 2지망은 없습니다.
            - 체크박스 문항에 같은 선택지 ID를 두 번 보내면 한 번만 저장합니다.
            - 실패하면 지원서·form 응답·답변을 하나도 남기지 않습니다.
            - 마감은 서버 도착 시각으로 판정합니다. 서류 접수 종료 시각 뒤 유예 시간(`app.recruiting.submission.closing-grace`, 기본 30초)까지 도착한 제출도 받습니다. 지원 가능 여부 조회와 화면 버튼에는 이 유예가 없습니다.
            - `clientRequestedAt`은 기록으로만 남기고 판정에 쓰지 않습니다.
            - 포트폴리오 문항(`PORTFOLIO`)은 링크(`textValue`)나 PDF 파일 하나(`fileIds`에 ID 하나) 중 하나로 답합니다. 파일은 포트폴리오 업로드 준비·완료 API로 먼저 올리고, 본인이 올린 포트폴리오 파일만 첨부할 수 있습니다.
            - 응답이 오지 않았으면 자동으로 다시 보내지 말고, 몇 초 뒤 내 지원서 목록을 조회합니다. 바로 조회하면 아직 처리 중이라 안 보일 수 있습니다.
            - 지원자가 다시 눌러 보내도 지원서는 하나입니다. 처리 중이면 `RECRUITING-0334`, 이미 저장됐으면 `RECRUITING-0301`을 받습니다.

            포트폴리오 답은 `answers`에 둘 중 하나로 넣습니다.

            ```json
            { "questionId": 46, "fileIds": ["2f52e402-c7eb-4138-ad3d-ab85a7e8f84f"] }
            ```

            ```json
            { "questionId": 46, "textValue": "https://example.com/portfolio" }
            ```

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 제출함 | 201 | - |
            | 내 학교 공고가 아님 | 409 | `RECRUITING-0331` |
            | 이 공고에 이미 지원서가 있음 (마감 뒤 다시 낸 경우 포함) | 409 | `RECRUITING-0301` |
            | 마감된 공고 (유예 뒤 도착, 제출 중 운영진이 마감한 경우 포함) | 409 | `RECRUITING-0332` |
            | 같은 기수 다른 학교에 제출한 지원서가 있음 | 409 | `RECRUITING-0302` |
            | 같은 기수 다른 회차에 제출한 지원서가 있음(불합격·합격 포함) | 409 | `RECRUITING-0303` |
            | 같은 회원이 동시에 두 번 제출, 앞 요청이 처리 중 (나중 요청) | 409 | `RECRUITING-0334` |
            | 같은 회원이 두 번 제출, 앞 요청이 끝남 (나중 요청) | 409 | `RECRUITING-0301` |
            | 운영진 작업과 겹쳐 락 대기 시간(`applicant-lock-timeout`, 기본 10초)을 넘김 | 409 | `RECRUITING-0322` |
            | 답변 목록(`selectedOptionIds`·`fileIds`·`times`)에 빈 값 | 400 | `COMMON-400` |
            | 희망 파트 밖 문항에 답함 | 400 | `RECRUITING-0324` |
            | 면접 가능 시간 칸 밖의 시각 | 400 | `RECRUITING-0333` |
            | 본인 포트폴리오 파일이 아님 | 403 | `STORAGE-0016` |
            | 업로드 완료로 등록하지 않은 파일 | 400 | `STORAGE-0002` |
            | 없는 파일 | 404 | `STORAGE-0001` |
            | 한 답에 파일을 여러 개 보내거나 링크와 파일을 함께 보냄 | 400 | `RECRUITING-0335` |
            | 필수 문항을 빠뜨림 | 400 | `FORM-0010` |
            | 하나만 고르는 문항에 선택지를 여러 개 보냄 (같은 ID 중복 포함) | 400 | `FORM-0023` |
            | 진행 중·마감 탭에 보이지 않는 공고 | 404 | `RECRUITING-0002` |
            | 회원에게 학교가 없음 | 400 | `MEMBER-0009` |
            | 로그인하지 않음 | 401 | `SECURITY-0001` 등 인증 오류 |

            지원할 수 없는 사유가 여러 개면 판정 순서의 첫 사유 오류 하나만 응답합니다. 순서는 지원 가능 여부 조회의 `reasons` 설명을 봅니다.
            """
    )
    public RecruitingApplicationSubmittedV2Response submit(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @Valid @RequestBody SubmitRecruitingApplicationV2Request request,
        HttpServletRequest servletRequest
    ) {
        Instant arrivedAt = clock.instant();
        Long memberId = memberPrincipal.getMemberId();
        try {
            return RecruitingApplicationSubmittedV2Response.from(submitApplicationUseCase.submit(
                request.toCommand(memberId, servletRequest.getRemoteAddr(), arrivedAt)
            ));
        } catch (RuntimeException exception) {
            failureRecorder.recordIfServerFault(memberId, request.noticeId(), arrivedAt, exception);
            throw exception;
        }
    }

    @PostMapping("/portfolio-uploads")
    @Operation(
        operationId = "RECRUITING-APPLICATION-206",
        summary = "포트폴리오 업로드 준비",
        description = """
            지원서의 포트폴리오 문항에 첨부할 PDF 파일의 업로드 URL을 받습니다.

            1. 이 API로 `fileId`와 업로드 URL을 받습니다.
            2. 받은 `uploadUrl`로 `uploadMethod`(PUT) 요청을 보내 파일을 올립니다. 받은 `headers`를 그대로 붙입니다.
            3. 포트폴리오 업로드 완료 API로 등록합니다.
            4. 지원서 제출에서 포트폴리오 문항 답의 `fileIds`에 `fileId` 하나를 넣습니다.

            - PDF 파일 하나, 200MB 이하만 받습니다. 링크로 낼 때는 이 API를 쓰지 않고 제출할 때 `textValue`에 링크를 넣습니다.
            - 지금 이 공고에 지원할 수 있는 회원만 받을 수 있습니다. 판정은 지원 가능 여부 조회와 같습니다.
            - 업로드 URL에는 만료 시각(`expiresAt`)이 있습니다. 지나면 다시 준비합니다.
            - 첨부를 지우거나 바꿀 때는 지원서에서 `fileId`를 빼거나 새로 준비한 `fileId`를 넣으면 됩니다. 제출하지 않은 파일은 지원서에 남지 않습니다.

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 업로드 URL을 받음 | 200 | - |
            | PDF가 아님(`contentType`이 `application/pdf`가 아님) | 400 | `COMMON-400` |
            | 파일 이름이 255자를 넘음 | 400 | `COMMON-400` |
            | 파일 이름의 확장자가 `pdf`가 아님 | 400 | `STORAGE-0004` |
            | 200MB를 넘음 | 400 | `STORAGE-0005` |
            | 내 학교 공고가 아님 | 409 | `RECRUITING-0331` |
            | 이 공고에 이미 지원서가 있음 | 409 | `RECRUITING-0301` |
            | 마감된 공고 | 409 | `RECRUITING-0332` |
            | 같은 기수 다른 학교에 제출한 지원서가 있음 | 409 | `RECRUITING-0302` |
            | 같은 기수 다른 회차에 제출한 지원서가 있음(불합격·합격 포함) | 409 | `RECRUITING-0303` |
            | 진행 중·마감 탭에 보이지 않는 공고 | 404 | `RECRUITING-0002` |
            | 회원에게 학교가 없음 | 400 | `MEMBER-0009` |
            | 로그인하지 않음 | 401 | `SECURITY-0001` 등 인증 오류 |
            """
    )
    public RecruitingPortfolioUploadV2Response preparePortfolioUpload(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @Valid @RequestBody PrepareRecruitingPortfolioUploadV2Request request
    ) {
        return RecruitingPortfolioUploadV2Response.from(portfolioUploadUseCase.prepare(
            memberPrincipal.getMemberId(),
            request.noticeId(),
            request.fileName(),
            request.contentType(),
            request.fileSize()
        ));
    }

    @PutMapping("/portfolio-uploads/{fileId}/confirmation")
    @Operation(
        operationId = "RECRUITING-APPLICATION-207",
        summary = "포트폴리오 업로드 완료",
        description = """
            업로드 URL로 파일을 다 올린 뒤 호출해 업로드를 등록합니다. 등록한 파일만 지원서에 첨부할 수 있습니다.

            - 본인이 포트폴리오 업로드 준비로 받은 파일만 등록합니다.
            - 이미 등록한 파일을 다시 등록해도 200입니다.

            | 상황 | 상태 | 오류 코드 |
            |---|---|---|
            | 등록함 | 200 | - |
            | 파일이 없음 | 404 | `STORAGE-0001` |
            | 아직 업로드 URL로 파일을 올리지 않음 | 400 | `STORAGE-0002` |
            | 올린 파일이 200MB를 넘음 | 400 | `STORAGE-0005` |
            | 준비할 때 알린 크기와 올린 파일 크기가 다름 | 400 | `STORAGE-0014` |
            | 올린 파일 형식이 준비할 때 알린 형식과 다름 | 400 | `STORAGE-0006` |
            | 본인이 준비한 포트폴리오 파일이 아님 | 403 | `STORAGE-0016` |
            | 로그인하지 않음 | 401 | `SECURITY-0001` 등 인증 오류 |
            """
    )
    public RecruitingPortfolioUploadConfirmationV2Response confirmPortfolioUpload(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable String fileId
    ) {
        portfolioUploadUseCase.confirm(memberPrincipal.getMemberId(), fileId);
        return new RecruitingPortfolioUploadConfirmationV2Response(fileId);
    }
}
