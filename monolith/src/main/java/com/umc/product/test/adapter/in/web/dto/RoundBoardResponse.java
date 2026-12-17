package com.umc.product.test.adapter.in.web.dto;

import java.time.Instant;
import java.util.List;

import com.umc.product.test.domain.rehearsal.RoundBoard;
import com.umc.product.test.domain.rehearsal.RoundBoard.Chapter;

public record RoundBoardResponse(Instant observedAt, List<Chapter> chapters) {
    public static RoundBoardResponse from(RoundBoard board) {
        return new RoundBoardResponse(board.observedAt(), board.chapters());
    }
}
