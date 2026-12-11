ALTER TABLE recruiting_activity_part ADD CONSTRAINT uk_recruiting_activity_part_gisu_and_id UNIQUE (gisu_id, id);

ALTER TABLE curriculum
    ADD COLUMN activity_part_id BIGINT,
    ADD COLUMN activity_part_order INTEGER,
    ADD CONSTRAINT fk_curriculum_activity_part FOREIGN KEY (gisu_id, activity_part_id)
        REFERENCES recruiting_activity_part (gisu_id, id),
    ADD CONSTRAINT curriculum_activity_part_shape_check CHECK (
        (activity_part_id IS NULL AND activity_part_order IS NULL) OR
        (activity_part_id IS NOT NULL AND activity_part_order IS NOT NULL AND part IS NULL)
    );

CREATE INDEX ix_curriculum_activity_part_order ON curriculum (gisu_id, activity_part_id, activity_part_order);
