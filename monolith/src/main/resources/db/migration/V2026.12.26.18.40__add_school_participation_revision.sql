ALTER TABLE gisu_school_participation
    ADD COLUMN revision UUID NOT NULL DEFAULT gen_random_uuid();
