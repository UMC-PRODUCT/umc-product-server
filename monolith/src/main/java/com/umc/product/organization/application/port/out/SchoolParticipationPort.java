package com.umc.product.organization.application.port.out;

import java.util.Set;

public interface SchoolParticipationPort {

    Set<Long> listSchoolIds(Long gisuId);

    boolean participatesInAnotherGisu(Long gisuId, Long schoolId);

    boolean register(Long gisuId, Long schoolId);

    boolean remove(Long gisuId, Long schoolId);
}
