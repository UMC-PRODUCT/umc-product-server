package com.umc.product.test.adapter.in.web;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.annotation.Public;
import com.umc.product.test.adapter.in.web.dto.StartingLineResponse;
import com.umc.product.test.application.port.in.command.SeedStartingLineUseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/test/seed/projects")
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
@Public
@Tag(name = "Test | 시딩")
public class StartingLineSeedController {

    private final SeedStartingLineUseCase seedStartingLineUseCase;

    @PostMapping("/starting-line")
    @Operation(operationId = "SEED-003-L", summary = "프로젝트 출발선 생성", description = """
        11기 다섯 지부를 운영과 같은 "디자인 매칭이 끝나고 개발자 매칭을 앞둔" 상태로 만듭니다.
        QA 시딩(/test/seed/qa)을 먼저 실행해야 합니다.
        지부마다 명단 순서상 마지막 PLAN 2명은 프로젝트 없이 둡니다. 나머지 PLAN은 PO가 정보와 지원 폼을 쓰고 제출한 뒤
        superadmin이 TO를 넣고 공개합니다. 첫 PLAN 2명의 프로젝트는 QA 프로젝트로 표시해 봇 결정에서 뺍니다.
        TO는 프로젝트마다 디자인 1명과 개발 파트 하나(Web PE 또는 Mobile PE)입니다. 지부 매칭 인원(지부 이동 반영)의 개발 파트 인원을
        모두 프로젝트에 나눕니다. 출발선 뒤에는 디자인 차수가 지나 있어 운영과 같이 그 지부의 TO를 고칠 수 없습니다(PROJECT-0250).
        그래서 프로젝트 없는 PLAN 2명으로 운영진 직접 등록과 TO 입력은 시험할 수 없습니다.
        지부 프로젝트가 모두 공개된 뒤에만 다음을 만듭니다. 매칭 차수가 시작되면 TO를 고칠 수 없기 때문입니다.
        1) 3주 전에 끝난 기획-디자인 1·2·3차·랜덤 차수(자동 선발·발표 완료)
        2) 지부 디자이너를 명단 순서로 프로젝트마다 1명씩 1차 디자인 차수 선발 팀원으로 배치. 남는 디자이너는 팀 없이 둡니다
        3) 시딩한 날 KST 자정 기준 7일 뒤 시작하는 기획-개발자 1·2·3차·랜덤 차수(운영 차수 등록 API와 같은 경로)
        다시 부르면 PO와 지부마다 남은 단계만 실행합니다. 처음부터 다시 하려면 DELETE /test/seed/projects 뒤에 부릅니다.
        """)
    public StartingLineResponse seed() {
        return StartingLineResponse.from(seedStartingLineUseCase.seed());
    }
}
