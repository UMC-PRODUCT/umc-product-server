package com.umc.product.test.domain.startingline;

import java.util.Optional;

public enum ChapterStep {
    PUBLISH_PROJECTS,
    INSERT_DESIGN_ROUNDS,
    PLACE_DESIGNERS,
    REGISTER_DEVELOPER_ROUNDS;

    public static Optional<ChapterStep> next(ChapterState state) {
        if (!state.projectsPublished()) {
            return Optional.of(PUBLISH_PROJECTS);
        }
        if (!state.hasDesignRounds()) {
            return Optional.of(INSERT_DESIGN_ROUNDS);
        }
        if (state.missingDesigners() > 0) {
            return Optional.of(PLACE_DESIGNERS);
        }
        if (!state.hasDeveloperRounds()) {
            return Optional.of(REGISTER_DEVELOPER_ROUNDS);
        }
        return Optional.empty();
    }

    public record ChapterState(
        boolean projectsPublished,
        boolean hasDesignRounds,
        int missingDesigners,
        boolean hasDeveloperRounds
    ) {
    }
}
