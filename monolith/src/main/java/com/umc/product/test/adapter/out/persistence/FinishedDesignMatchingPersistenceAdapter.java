package com.umc.product.test.adapter.out.persistence;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.test.application.port.out.FinishedDesignMatchingWritePort;
import com.umc.product.test.domain.startingline.DesignerPlacement;
import com.umc.product.test.domain.startingline.MatchingSchedule.ScheduledRound;

import jakarta.persistence.EntityManager;

@Component
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
public class FinishedDesignMatchingPersistenceAdapter implements FinishedDesignMatchingWritePort {

    private final EntityManager entityManager;
    private final Duration deadlineBuffer;

    public FinishedDesignMatchingPersistenceAdapter(
        EntityManager entityManager,
        @Value("${app.project.matching-round.deadline-buffer-minutes:1}") long deadlineBufferMinutes
    ) {
        this.entityManager = entityManager;
        this.deadlineBuffer = Duration.ofMinutes(deadlineBufferMinutes);
    }

    @Override
    @Transactional
    public void insertFinishedDesignRounds(Long chapterId, List<ScheduledRound> rounds) {
        Instant now = Instant.now();
        for (ScheduledRound round : rounds) {
            entityManager.createNativeQuery("""
                    INSERT INTO project_matching_round
                        (created_at, updated_at, name, type, phase, chapter_id, starts_at, ends_at, decision_deadline,
                         result_publish_at, result_published_at, auto_decision_executed_at)
                    VALUES (:now, :now, :name, :type, :phase, :chapterId, :startsAt, :endsAt, :decisionDeadline,
                            :resultPublishAt, :resultPublishAt, :autoDecisionExecutedAt)
                    """)
                .setParameter("now", now)
                .setParameter("name", round.name())
                .setParameter("type", round.type().name())
                .setParameter("phase", round.phase().name())
                .setParameter("chapterId", chapterId)
                .setParameter("startsAt", round.startsAt())
                .setParameter("endsAt", round.endsAt())
                .setParameter("decisionDeadline", round.decisionDeadline())
                .setParameter("resultPublishAt", round.resultPublishAt())
                .setParameter("autoDecisionExecutedAt", round.decisionDeadline().plus(deadlineBuffer))
                .executeUpdate();
        }
    }

    @Override
    @Transactional
    public int placeMissingDesigners(Long gisuId, Long roundId, List<DesignerPlacement> placements) {
        Instant now = Instant.now();
        int inserted = 0;
        for (DesignerPlacement placement : placements) {
            inserted += entityManager.createNativeQuery("""
                    INSERT INTO project_member
                        (created_at, updated_at, project_id, member_id, part, is_leader, status,
                         decided_member_id, decided_at, status_updated_at, assigned_matching_round_id)
                    SELECT :now, :now, p.id, :memberId, 'DESIGN', FALSE, 'ACTIVE',
                           p.product_owner_member_id, r.decision_deadline, r.result_published_at, r.id
                    FROM project p, project_matching_round r
                    WHERE p.id = :projectId AND r.id = :roundId
                      AND NOT EXISTS (SELECT 1 FROM project_member pm
                                      WHERE pm.project_id = p.id AND pm.part = 'DESIGN'
                                        AND pm.status IN ('ACTIVE', 'PENDING_PUBLICATION'))
                      AND NOT EXISTS (SELECT 1 FROM project_member pm JOIN project other ON other.id = pm.project_id
                                      WHERE pm.member_id = :memberId AND other.gisu_id = :gisuId
                                        AND pm.status IN ('ACTIVE', 'PENDING_PUBLICATION'))
                    """)
                .setParameter("now", now)
                .setParameter("memberId", placement.designerMemberId())
                .setParameter("projectId", placement.projectId())
                .setParameter("roundId", roundId)
                .setParameter("gisuId", gisuId)
                .executeUpdate();
        }
        return inserted;
    }
}
