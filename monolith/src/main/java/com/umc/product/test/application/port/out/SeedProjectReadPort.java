package com.umc.product.test.application.port.out;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.test.domain.rehearsal.RoundSnapshot;
import com.umc.product.test.domain.startingline.OwnedProject;

/**
 * 리허설 판단에 쓰는 프로젝트 사실을 DB에서 직접 읽는다. 운영 조회 화면과 같은 코드 경로를 쓰지 않아,
 * 그 화면들을 확인하는 기준값이 된다.
 */
public interface SeedProjectReadPort {

    /**
     * PO들이 그 기수에 가진 DRAFT·승인 대기·진행 중 프로젝트. PO마다 가장 먼저 만든 하나만 돌려준다.
     */
    List<OwnedProject> listOwnedProjects(Long gisuId, Collection<Long> ownerMemberIds);

    /**
     * 지부의 중앙 확정 인원에서 리허설 PO가 아닌 진행 중 프로젝트가 이미 쓴 TO를 뺀 파트별 남은 인원.
     * 확정 인원이 없는 파트는 빠진다.
     */
    Map<ChallengerPart, Integer> remainingPopulation(Long gisuId, Long chapterId, Collection<Long> seedOwnerIds);

    Optional<RoundSnapshot> findRoundSnapshot(Long roundId);

    Set<Long> listProjectsWithDesigner(Collection<Long> projectIds);

    Set<Long> listMembersWithTeam(Long gisuId, Collection<Long> memberIds);
}
