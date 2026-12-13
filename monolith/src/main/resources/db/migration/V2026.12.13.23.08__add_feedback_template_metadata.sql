ALTER TABLE user_feedback_template
    ADD COLUMN description VARCHAR(500),
    ADD COLUMN publish_at TIMESTAMP(6) WITH TIME ZONE;
