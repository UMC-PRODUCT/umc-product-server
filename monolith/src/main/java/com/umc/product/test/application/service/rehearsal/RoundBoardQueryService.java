package com.umc.product.test.application.service.rehearsal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.test.application.port.in.query.GetRoundBoardUseCase;
import com.umc.product.test.application.port.out.ListMatchingRoundsPort;
import com.umc.product.test.domain.rehearsal.RoundBoard;

@Service
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@Transactional(readOnly = true)
public class RoundBoardQueryService implements GetRoundBoardUseCase {

    private final GetGisuUseCase getGisuUseCase;
    private final ListMatchingRoundsPort listMatchingRoundsPort;
    private final Clock clock;
    private final Duration deadlineBuffer;

    public RoundBoardQueryService(
        GetGisuUseCase getGisuUseCase,
        ListMatchingRoundsPort listMatchingRoundsPort,
        Clock clock,
        @Value("${app.project.matching-round.deadline-buffer-minutes:1}") long deadlineBufferMinutes
    ) {
        this.getGisuUseCase = getGisuUseCase;
        this.listMatchingRoundsPort = listMatchingRoundsPort;
        this.clock = clock;
        this.deadlineBuffer = Duration.ofMinutes(deadlineBufferMinutes);
    }

    @Override
    public RoundBoard get() {
        Instant now = clock.instant();
        List<RoundBoard.Row> rows = getGisuUseCase.findActiveGisu()
            .map(GisuInfo::gisuId)
            .map(listMatchingRoundsPort::listByGisuId)
            .orElse(List.of());
        return RoundBoard.of(rows, now, deadlineBuffer);
    }
}
