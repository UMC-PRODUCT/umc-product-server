package com.umc.product.test.application.port.out;

import java.util.List;

import com.umc.product.test.domain.rehearsal.RoundBoard;

public interface ListMatchingRoundsPort {

    /** 기수의 모든 지부 매칭 차수를 쿼리 한 번으로 읽는다. */
    List<RoundBoard.Row> listByGisuId(Long gisuId);
}
