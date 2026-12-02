package com.umc.product.test.application.port.out;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import com.umc.product.test.application.port.out.dto.ChapterRoundRow;
import com.umc.product.test.domain.startingline.DesignerPlacement;
import com.umc.product.test.domain.startingline.MatchingSchedule.ScheduledRound;

public interface StartingLineMatchingPort {

    List<ChapterRoundRow> listRounds(Long chapterId);

    void insertFinishedRounds(Long chapterId, List<ScheduledRound> rounds);

    Set<Long> listProjectsWithDesigner(Collection<Long> projectIds);

    Set<Long> listMembersWithTeam(Long gisuId, Collection<Long> memberIds);

    int insertDesigners(Long gisuId, Long roundId, List<DesignerPlacement> placements);
}
