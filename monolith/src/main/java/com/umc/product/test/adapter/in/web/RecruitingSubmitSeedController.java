package com.umc.product.test.adapter.in.web;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.annotation.Public;
import com.umc.product.test.adapter.in.web.dto.SeedRecruitingSubmitRequest;
import com.umc.product.test.adapter.in.web.dto.SeedRecruitingSubmitResponse;
import com.umc.product.test.application.port.in.command.SeedRecruitingSubmitUseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/test/seed/recruiting")
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
@Public
@Tag(name = "Test | 시딩")
public class RecruitingSubmitSeedController {

    private final SeedRecruitingSubmitUseCase seedRecruitingSubmitUseCase;

    @PostMapping("/submit-spike")
    @Operation(operationId = "SEED-008", summary = "리크루팅 제출 부하 테스트 공고 생성", description = """
        k6 recruiting-submit 시나리오가 쓸 데이터를 한 번에 만듭니다.
        새 학교 하나, 그 학교 지원자 회원 memberCount명, SUPER_ADMIN 운영진 1명을 만들고,
        운영진이 하는 순서대로 시즌(웹 파트 정원 = memberCount) → 정규 회차 → 지원 양식 → 공개(OPEN)를 진행합니다.
        기수는 오늘을 포함하는 기수를 쓰고, 없을 때만 다음 기수를 만듭니다.
        서류 접수는 [시드 시각 - openedSecondsBefore, 시드 시각 + deadlineSeconds) 이고 면접은 없습니다.
        지원 양식: 공통 섹션(필수 단답, 필수 단일 선택, 선택 체크박스) + 웹 파트 섹션(필수 장문).
        응답의 exampleSubmitBody 를 POST /api/v2/recruiting/applications 에 그대로 보내면 201 입니다.
        회원 비밀번호를 해시하므로 회원 수에 비례해 오래 걸립니다(로컬 노트북 기준 회원 100명에 약 7초).
        부를 때마다 새 학교·회원·공고를 추가하고 기존 데이터를 지우지 않습니다.
        """)
    public SeedRecruitingSubmitResponse seed(@RequestBody(required = false) @Valid SeedRecruitingSubmitRequest request) {
        SeedRecruitingSubmitRequest effective = request == null
            ? new SeedRecruitingSubmitRequest(null, null, null)
            : request;
        return SeedRecruitingSubmitResponse.from(seedRecruitingSubmitUseCase.seed(effective.toCommand()));
    }
}
