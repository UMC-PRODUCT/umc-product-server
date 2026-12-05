package com.umc.product.test.adapter.out.persistence;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.umc.product.project.domain.enums.MatchingType;
import com.umc.product.test.application.port.out.ListMatchingRoundsPort;
import com.umc.product.test.domain.rehearsal.RoundBoard;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

@Component
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class MatchingRoundListPersistenceAdapter implements ListMatchingRoundsPort {

    private final EntityManager entityManager;

    @Override
    @SuppressWarnings("unchecked")
    public List<RoundBoard.Row> listByGisuId(Long gisuId) {
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT c.id, c.name, r.type, r.name, %s
                FROM project_matching_round r
                JOIN chapter c ON c.id = r.chapter_id
                WHERE c.gisu_id = :gisuId
                ORDER BY c.id, r.id
                """.formatted(MatchingRoundRows.TIME_COLUMNS))
            .setParameter("gisuId", gisuId)
            .getResultList();
        return rows.stream()
            .map(row -> new RoundBoard.Row(MatchingRoundRows.toLong(row[0]), (String) row[1],
                MatchingType.valueOf((String) row[2]), (String) row[3], MatchingRoundRows.roundTimes(row, 4)))
            .toList();
    }
}
