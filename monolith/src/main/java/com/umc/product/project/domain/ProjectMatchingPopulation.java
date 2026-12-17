package com.umc.product.project.domain;

import com.umc.product.common.BaseEntity;
import com.umc.product.common.domain.enums.ChallengerPart;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 가입 여부와 무관하게 중앙에서 확정한 기수·지부·파트별 매칭 참여 인원. */
@Entity
@Table(name = "project_matching_population", uniqueConstraints = @UniqueConstraint(
    name = "uk_project_matching_population_scope", columnNames = {"gisu_id", "chapter_id", "part"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProjectMatchingPopulation extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long gisuId;
    @Column(nullable = false)
    private Long chapterId;
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private ChallengerPart part;
    @Column(nullable = false)
    private Long participantCount;
}
