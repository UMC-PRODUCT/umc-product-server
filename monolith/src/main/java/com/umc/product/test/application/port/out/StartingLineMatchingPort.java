package com.umc.product.test.application.port.out;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import com.umc.product.test.application.port.out.dto.ChapterRoundRow;
import com.umc.product.test.domain.startingline.DesignerPlacement;
import com.umc.product.test.domain.startingline.MatchingSchedule.ScheduledRound;

/**
 * 출발선의 "이미 끝난 디자인 매칭"을 테스트 전용 SQL로 읽고 쓴다. 운영 UseCase로 지난 차수를 만들면 커밋 뒤 타이머가 실제
 * 자동 선발·랜덤 배정을 돌리므로, 자동 선발과 발표가 끝난 행을 직접 넣는다.
 */
public interface StartingLineMatchingPort {

    List<ChapterRoundRow> listRounds(Long chapterId);

    /** 자동 선발과 결과 공개를 마친 차수로 한 트랜잭션에 넣는다. */
    void insertFinishedRounds(Long chapterId, List<ScheduledRound> rounds);

    /** 활성·발표 대기 디자인 팀원이 있는 프로젝트. */
    Set<Long> listProjectsWithDesigner(Collection<Long> projectIds);

    /** 그 기수에 활성·발표 대기 팀이 있는 회원. */
    Set<Long> listMembersWithTeam(Long gisuId, Collection<Long> memberIds);

    /**
     * 디자이너를 그 차수에서 선발·발표된 활성 팀원으로 넣는다. 넣는 순간에 프로젝트에 디자이너가 있거나 회원에게 팀이 있으면 그
     * 자리는 건너뛴다.
     *
     * @return 넣은 행 수
     */
    int insertDesigners(Long gisuId, Long roundId, List<DesignerPlacement> placements);
}
