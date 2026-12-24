CREATE TABLE recruiting_activity_part_curriculum_draft (
    activity_part_id BIGINT PRIMARY KEY REFERENCES recruiting_activity_part(id) ON DELETE CASCADE,
    revision VARCHAR(36) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    content JSONB NOT NULL CHECK (jsonb_typeof(content) = 'array')
);
