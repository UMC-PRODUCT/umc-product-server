CREATE TABLE recruiting_settings_initializer (
    gisu_id BIGINT PRIMARY KEY REFERENCES gisu (id) ON DELETE CASCADE,
    member_id BIGINT NOT NULL REFERENCES member (id) ON DELETE CASCADE
);

CREATE INDEX ix_recruiting_settings_initializer_member_id ON recruiting_settings_initializer (member_id);

CREATE FUNCTION expire_recruiting_settings_initializer()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    DELETE FROM recruiting_settings_initializer WHERE gisu_id = NEW.id;
    RETURN NEW;
END;
$$;

CREATE TRIGGER expire_recruiting_settings_initializer
    AFTER UPDATE OF is_active ON gisu
    FOR EACH ROW
    WHEN (NEW.is_active IS TRUE AND OLD.is_active IS DISTINCT FROM NEW.is_active)
    EXECUTE FUNCTION expire_recruiting_settings_initializer();
