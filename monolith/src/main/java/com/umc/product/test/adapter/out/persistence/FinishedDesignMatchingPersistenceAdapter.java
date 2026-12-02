package com.umc.product.test.adapter.out.persistence;

import java.time.Instant;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.test.application.port.out.FinishedDesignMatchingWritePort;
import com.umc.product.test.domain.startingline.DesignerPlacement;
import com.umc.product.test.domain.startingline.MatchingSchedule.DesignerSelection;
import com.umc.product.test.domain.startingline.MatchingSchedule.FinishedRound;
import com.umc.product.test.domain.startingline.MatchingSchedule.ScheduledRound;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

@Component
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class FinishedDesignMatchingPersistenceAdapter implements FinishedDesignMatchingWritePort {

    private final EntityManager entityManager;

    @Override
    @Transactional
    public void insertFinishedDesignRounds(Long chapterId, List<FinishedRound> rounds) {
        Instant now = Instant.now();
        for (FinishedRound finished : rounds) {
            ScheduledRound round = finished.round();
            entityManager.createNativeQuery("""
                    INSERT INTO project_matching_round
                        (created_at, updated_at, name, type, phase, chapter_id, starts_at, ends_at, decision_deadline,
                         result_publish_at, result_published_at, auto_decision_executed_at)
                    VALUES (:now, :now, :name, :type, :phase, :chapterId, :startsAt, :endsAt, :decisionDeadline,
                            :resultPublishAt, :resultPublishedAt, :autoDecisionExecutedAt)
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
                .setParameter("resultPublishedAt", finished.resultPublishedAt())
                .setParameter("autoDecisionExecutedAt", finished.autoDecisionExecutedAt())
                .executeUpdate();
        }
    }

    @Override
    @Transactional
    public int placeMissingDesigners(Long gisuId, DesignerSelection selection, List<DesignerPlacement> placements) {
        Instant now = Instant.now();
        int inserted = 0;
        for (DesignerPlacement placement : placements) {
            inserted += entityManager.createNativeQuery("""
                    INSERT INTO project_member
                        (created_at, updated_at, project_id, member_id, part, is_leader, status,
                         decided_member_id, decided_at, status_updated_at, assigned_matching_round_id)
                    SELECT :now, :now, p.id, :memberId, 'DESIGN', FALSE, 'ACTIVE',
                           p.product_owner_member_id, :decidedAt, :statusUpdatedAt, :roundId
                    FROM project p
                    WHERE p.id = :projectId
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
                .setParameter("roundId", selection.roundId())
                .setParameter("decidedAt", selection.decidedAt())
                .setParameter("statusUpdatedAt", selection.statusUpdatedAt())
                .setParameter("gisuId", gisuId)
                .executeUpdate();
        }
        return inserted;
    }
}
