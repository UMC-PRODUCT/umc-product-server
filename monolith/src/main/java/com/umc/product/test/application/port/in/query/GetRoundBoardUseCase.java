package com.umc.product.test.application.port.in.query;

import com.umc.product.test.domain.rehearsal.RoundBoard;

/**
 * 활성 기수의 매칭 차수 진행판. 활성 기수가 없으면 지부가 빈 진행판.
 */
public interface GetRoundBoardUseCase {
    RoundBoard get();
}
