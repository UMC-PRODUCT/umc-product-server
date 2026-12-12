package com.umc.product.recruiting.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumPublicationInfo;

public interface ActivityPartCurriculumPublicationPort {

    Optional<ActivityPartCurriculumPublicationInfo> findByRevision(Long partId, String revision);

    List<ActivityPartCurriculumPublicationInfo> listCurrentAndPending(Long partId, Instant now);

    void save(Long partId, ActivityPartCurriculumPublicationInfo publication);
}
