-- Médias (images) des boutiques. Les fichiers sont dans Garage (S3) ; la base garde leur état et leurs tailles.
-- Conventions : docs/donnees.md

CREATE FUNCTION media.current_shop_id() RETURNS uuid
    LANGUAGE sql STABLE AS $$
SELECT nullif(current_setting('app.shop_id', true), '')::uuid
$$;

CREATE TABLE media.media (
    shop_id        uuid        NOT NULL,
    id             uuid        NOT NULL,
    status         text        NOT NULL,
    content_type   text        NOT NULL,
    size_bytes     bigint      NOT NULL,
    width          integer,
    height         integer,
    widths         integer[]   NOT NULL DEFAULT '{}',
    version        integer     NOT NULL DEFAULT 1,
    failure_reason text,
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_media PRIMARY KEY (shop_id, id),
    CONSTRAINT ck_media_status CHECK (status IN ('PENDING_UPLOAD', 'PROCESSING', 'READY', 'FAILED')),
    CONSTRAINT ck_media_content_type CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    CONSTRAINT ck_media_size_positive CHECK (size_bytes > 0)
);

COMMENT ON TABLE media.media IS 'Images téléversées : original dans S3, puis une version WebP par largeur';
COMMENT ON COLUMN media.media.widths IS 'Largeurs générées (srcset) ; URL shops/<shop>/media/<id>/v<version>/<largeur>.webp';
COMMENT ON COLUMN media.media.version IS 'Fait partie des URL : une nouvelle version change l''URL, le cache immuable reste juste';

CREATE INDEX ix_media_shop_id_created_at ON media.media (shop_id, created_at DESC);

CREATE FUNCTION media.set_updated_at() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_media_updated_at
    BEFORE UPDATE ON media.media
    FOR EACH ROW EXECUTE FUNCTION media.set_updated_at();

ALTER TABLE media.media ENABLE ROW LEVEL SECURITY;
ALTER TABLE media.media FORCE ROW LEVEL SECURITY;
CREATE POLICY pol_media_isolation ON media.media
    USING (shop_id = media.current_shop_id()) WITH CHECK (shop_id = media.current_shop_id());
