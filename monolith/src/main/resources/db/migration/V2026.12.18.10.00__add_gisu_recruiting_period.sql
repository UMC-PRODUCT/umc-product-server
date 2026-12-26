ALTER TABLE gisu
    ADD COLUMN recruiting_start_at TIMESTAMPTZ,
    ADD COLUMN recruiting_end_at TIMESTAMPTZ,
    ADD CONSTRAINT gisu_recruiting_period_check CHECK (
        (recruiting_start_at IS NULL AND recruiting_end_at IS NULL) OR
        (recruiting_start_at IS NOT NULL AND recruiting_end_at IS NOT NULL AND recruiting_start_at < recruiting_end_at)
    );
