package com.umc.product.test.adapter.in.web;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.annotation.Public;
import com.umc.product.test.adapter.in.web.dto.RoundBoardResponse;
import com.umc.product.test.application.port.in.query.GetRoundBoardUseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/test/seed/matching/rounds")
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
@Public
@Tag(name = "Test | 매칭 리허설")
public class MatchingRoundBoardController {

    private final GetRoundBoardUseCase getRoundBoardUseCase;

    @GetMapping
    @Operation(operationId = "SEED-010-L", summary = "매칭 차수 목록", description = """
        활성 기수의 지부마다 등록된 매칭 차수를 개발 매칭, 디자인 매칭 순서로 묶어 돌려줍니다. QA 콘솔(/test/console)이 이 목록으로 화면을 그립니다.
        차수마다 시각 네 개, 지금 단계(stage), 자동 선발·발표 여부를 담습니다.
        nextStep은 지금 차수 넘기기 API(POST .../{roundId}/advance)가 받아 주는 단계입니다. 서버가 일하는 중이거나,
        앞 차수가 아직 발표되지 않았거나, 이미 끝난 차수는 null입니다.
        waitUntil은 서버가 스스로 일을 끝낼 예정 시각입니다. 자동 선발 대기는 선발 마감 + 버퍼, 랜덤 배정 대기는
        3차 결과 공개 시각 + 버퍼(3차 미발표면 null), 발표 시각이 지났는데 아직 공개 전이면 발표 시각 + 3초입니다.
        활성 기수가 없으면 chapters가 빈 목록입니다.
        """)
    public RoundBoardResponse list() {
        return RoundBoardResponse.from(getRoundBoardUseCase.get());
    }
}
