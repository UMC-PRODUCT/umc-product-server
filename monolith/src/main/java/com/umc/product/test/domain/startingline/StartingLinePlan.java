package com.umc.product.test.domain.startingline;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.umc.product.test.domain.roster.RosterKey;

/**
 * @param qaOwners     QA가 직접 다룰 프로젝트의 PO. 공개와 TO는 시딩 프로젝트와 같고 봇 결정에서만 빠진다
 * @param seededOwners 나머지 프로젝트의 PO
 * @param designers    매칭 지부 기준 디자인 챌린저, 명단 순서
 */
public record StartingLinePlan(
    String chapter,
    List<RosterKey> withoutProject,
    List<RosterKey> qaOwners,
    List<RosterKey> seededOwners,
    List<RosterKey> designers
) {
    public StartingLinePlan {
        withoutProject = List.copyOf(withoutProject);
        qaOwners = List.copyOf(qaOwners);
        seededOwners = List.copyOf(seededOwners);
        designers = List.copyOf(designers);
    }

    /** 프로젝트를 가진 PO. QA 프로젝트가 먼저다. */
    public List<RosterKey> owners() {
        return Stream.concat(qaOwners.stream(), seededOwners.stream()).toList();
    }

    /** 끝난 디자인 매칭에서 팀이 된 짝. PO 순서와 디자이너 명단 순서를 앞에서부터 하나씩 맞춘다. */
    public List<DesignerSeat> designerSeats() {
        List<RosterKey> owners = owners();
        return IntStream.range(0, Math.min(owners.size(), designers.size()))
            .mapToObj(index -> new DesignerSeat(owners.get(index), designers.get(index)))
            .toList();
    }

    public List<RosterKey> teamlessDesigners() {
        return designers.subList(Math.min(owners().size(), designers.size()), designers.size());
    }

    public List<RosterKey> ownersWithoutDesigner() {
        List<RosterKey> owners = owners();
        return owners.subList(Math.min(owners.size(), designers.size()), owners.size());
    }

    public record DesignerSeat(RosterKey owner, RosterKey designer) {
    }
}
