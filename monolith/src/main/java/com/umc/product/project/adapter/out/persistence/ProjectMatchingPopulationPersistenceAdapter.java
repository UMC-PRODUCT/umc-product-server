package com.umc.product.project.adapter.out.persistence;

import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.project.application.port.out.LoadProjectMatchingPopulationPort;
import com.umc.product.project.domain.ProjectMatchingPopulation;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ProjectMatchingPopulationPersistenceAdapter implements LoadProjectMatchingPopulationPort {
    private final ProjectMatchingPopulationJpaRepository repository;

    @Override
    public Map<ChallengerPart, Long> countsByGisuAndChapter(Long gisuId, Long chapterId) {
        return repository.findAllByGisuIdAndChapterId(gisuId, chapterId).stream()
            .collect(Collectors.toMap(ProjectMatchingPopulation::getPart, ProjectMatchingPopulation::getParticipantCount));
    }
}
