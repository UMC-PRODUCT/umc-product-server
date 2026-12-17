package com.umc.product.test.application.port.out;

import java.util.List;

import com.umc.product.test.domain.rehearsal.RoundBoard;

public interface ListMatchingRoundsPort {

    List<RoundBoard.Row> listByGisuId(Long gisuId);
}
