CREATE TABLE recruiting_settings_initializer (
    gisu_id BIGINT PRIMARY KEY REFERENCES gisu (id) ON DELETE CASCADE,
    member_id BIGINT NOT NULL REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX ix_recruiting_settings_initializer_member_id ON recruiting_settings_initializer (member_id);
