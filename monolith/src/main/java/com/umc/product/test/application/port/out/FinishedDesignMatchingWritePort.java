package com.umc.product.test.application.port.out;

import java.util.List;

import com.umc.product.test.domain.startingline.DesignerPlacement;
import com.umc.product.test.domain.startingline.MatchingSchedule.DesignerSelection;
import com.umc.product.test.domain.startingline.MatchingSchedule.FinishedRound;

public interface FinishedDesignMatchingWritePort {

    void insertFinishedDesignRounds(Long chapterId, List<FinishedRound> rounds);

    int placeMissingDesigners(Long gisuId, DesignerSelection selection, List<DesignerPlacement> placements);
}
