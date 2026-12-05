package com.umc.product.project.adapter.out.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.umc.product.project.domain.ProjectMatchingPopulation;

public interface ProjectMatchingPopulationJpaRepository extends JpaRepository<ProjectMatchingPopulation, Long> {
    List<ProjectMatchingPopulation> findAllByGisuIdAndChapterId(Long gisuId, Long chapterId);
}
