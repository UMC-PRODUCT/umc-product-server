package com.umc.product.test.adapter.out.persistence;

import static com.umc.product.test.adapter.out.persistence.MatchingRoundRows.toInstant;
import static com.umc.product.test.adapter.out.persistence.MatchingRoundRows.toLong;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;
import com.umc.product.test.application.port.out.StartingLineMatchingPort;
import com.umc.product.test.application.port.out.dto.ChapterRoundRow;
import com.umc.product.test.domain.startingline.DesignerPlacement;
import com.umc.product.test.domain.startingline.MatchingSchedule.ScheduledRound;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

@Component
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class StartingLineMatchingPersistenceAdapter implements StartingLineMatchingPort {

    /** 운영 스케줄러가 선발 마감 뒤 이만큼 기다렸다가 자동 선발을 돌린다(deadline-buffer-minutes 기본값). */
    private static final Duration AUTO_DECISION_DELAY = Duration.ofMinutes(1);

    private final EntityManager entityManager;

    @Override
    @Transactional(readOnly = true)
    public List<ChapterRoundRow> listRounds(Long chapterId) {
        return rows("""
            SELECT r.id, r.type, r.phase, r.starts_at, r.ends_at, r.decision_deadline,
                   r.result_publish_at, r.result_published_at
            FROM project_matching_round r
            WHERE r.chapter_id = :chapterId
            ORDER BY r.type, r.starts_at
            """, Map.of("chapterId", chapterId))
            .stream()
            .map(row -> new ChapterRoundRow(toLong(row[0]), MatchingType.valueOf((String) row[1]),
                MatchingPhase.valueOf((String) row[2]), toInstant(row[3]), toInstant(row[4]), toInstant(row[5]),
                toInstant(row[6]), toInstant(row[7])))
            .toList();
    }

    @Override
    @Transactional
    public void insertFinishedRounds(Long chapterId, List<ScheduledRound> rounds) {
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
                .setParameter("autoDecisionExecutedAt", round.decisionDeadline().plus(AUTO_DECISION_DELAY))
                .executeUpdate();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> listProjectsWithDesigner(Collection<Long> projectIds) {
        if (projectIds.isEmpty()) {
            return Set.of();
        }
        return ids("""
            SELECT DISTINCT pm.project_id FROM project_member pm
            WHERE pm.project_id IN (:ids) AND pm.part = 'DESIGN' AND pm.status IN ('ACTIVE', 'PENDING_PUBLICATION')
            """, Map.of("ids", projectIds));
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> listMembersWithTeam(Long gisuId, Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Set.of();
        }
        return ids("""
            SELECT DISTINCT pm.member_id FROM project_member pm JOIN project p ON p.id = pm.project_id
            WHERE p.gisu_id = :gisuId AND pm.member_id IN (:ids) AND pm.status IN ('ACTIVE', 'PENDING_PUBLICATION')
            """, Map.of("gisuId", gisuId, "ids", memberIds));
    }

    @Override
    @Transactional
    public int insertDesigners(Long gisuId, Long roundId, List<DesignerPlacement> placements) {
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

    @SuppressWarnings("unchecked")
    private Set<Long> ids(String sql, Map<String, Object> parameters) {
        var query = entityManager.createNativeQuery(sql);
        parameters.forEach(query::setParameter);
        return ((List<Object>) query.getResultList()).stream().map(MatchingRoundRows::toLong)
            .collect(Collectors.toSet());
    }

    @SuppressWarnings("unchecked")
    private List<Object[]> rows(String sql, Map<String, Object> parameters) {
        var query = entityManager.createNativeQuery(sql);
        parameters.forEach(query::setParameter);
        return query.getResultList();
    }
}
