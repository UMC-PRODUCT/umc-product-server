package com.umc.product.test.domain.startingline;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.umc.product.test.domain.roster.RosterKey;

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

    public List<RosterKey> owners() {
        return Stream.concat(qaOwners.stream(), seededOwners.stream()).toList();
    }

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
