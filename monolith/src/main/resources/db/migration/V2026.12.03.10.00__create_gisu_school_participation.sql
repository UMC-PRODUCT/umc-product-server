CREATE TABLE gisu_school_participation (
    gisu_id bigint NOT NULL REFERENCES gisu (id),
    school_id bigint NOT NULL REFERENCES school (id) ON DELETE CASCADE,
    PRIMARY KEY (gisu_id, school_id)
);

CREATE INDEX ix_gisu_school_participation_school_id ON gisu_school_participation (school_id);

INSERT INTO gisu_school_participation (gisu_id, school_id)
SELECT DISTINCT c.gisu_id, cs.school_id
FROM chapter_school cs
JOIN chapter c ON c.id = cs.chapter_id
WHERE cs.school_id IS NOT NULL AND c.gisu_id IS NOT NULL
ON CONFLICT DO NOTHING;

CREATE FUNCTION register_school_participation_for_chapter()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    INSERT INTO gisu_school_participation (gisu_id, school_id)
    SELECT gisu_id, NEW.school_id
    FROM chapter
    WHERE id = NEW.chapter_id AND gisu_id IS NOT NULL AND NEW.school_id IS NOT NULL
    ON CONFLICT DO NOTHING;
    RETURN NEW;
END;
$$;

CREATE TRIGGER register_school_participation_for_chapter
AFTER INSERT OR UPDATE OF school_id, chapter_id ON chapter_school
FOR EACH ROW EXECUTE FUNCTION register_school_participation_for_chapter();
