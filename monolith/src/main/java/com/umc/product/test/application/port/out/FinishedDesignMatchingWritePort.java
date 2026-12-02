package com.umc.product.test.application.port.out;

import java.util.List;

import com.umc.product.test.domain.startingline.DesignerPlacement;
import com.umc.product.test.domain.startingline.MatchingSchedule.ScheduledRound;

public interface FinishedDesignMatchingWritePort {

    void insertFinishedDesignRounds(Long chapterId, List<ScheduledRound> rounds);

    int placeMissingDesigners(Long gisuId, Long roundId, List<DesignerPlacement> placements);
}
