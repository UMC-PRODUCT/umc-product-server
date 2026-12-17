ALTER TABLE gisu_school_participation
    ADD COLUMN school_name VARCHAR(255),
    ADD COLUMN short_name VARCHAR(255),
    ADD COLUMN remark TEXT,
    ADD COLUMN logo_image_id VARCHAR(255),
    ADD COLUMN logo_overridden BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN links JSONB,
    ADD COLUMN settings_updated_at TIMESTAMPTZ;
