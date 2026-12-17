ALTER TABLE gisu_school_participation
    DROP CONSTRAINT gisu_school_participation_gisu_id_fkey,
    ADD CONSTRAINT gisu_school_participation_gisu_id_fkey
        FOREIGN KEY (gisu_id) REFERENCES gisu (id) ON DELETE CASCADE;
