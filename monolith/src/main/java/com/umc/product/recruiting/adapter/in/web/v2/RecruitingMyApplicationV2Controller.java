package com.umc.product.recruiting.adapter.in.web.v2;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingMyApplicationsV2Response;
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

    @GetMapping
    @Operation(
        operationId = "RECRUITING-APPLICATION-203",
        summary = "내 지원서 목록 조회",
        description = """
            로그인한 회원이 제출한 지원서를 제출 최신순으로 조회합니다.

            - 기수·학교와 상관없이 내가 제출한 지원서를 모두 담습니다. v1로 낸 지원서, 지난 기수, 전학 전 학교 지원서도 들어갑니다.
            - 작성 중·철회 지원서와 지워진 회차의 지원서는 뺍니다.
            - 학교는 지원한 회차의 학교입니다. 회원의 지금 학교, 학교의 기수 참여·지부 배정과 상관없습니다.
            - 결과(`result`)는 판정을 그 결과의 발표 시각 전까지 `PENDING`으로 숨깁니다. 공고 칩(`noticeStatus`)은 공고 탭의 마감 판정과 같습니다.
            - 정렬은 제출 시각 내림차순, 같으면 지원서 ID 내림차순, 제출 시각이 없으면 맨 뒤입니다.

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
}
