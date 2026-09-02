ALTER TABLE organizations
    ADD COLUMN logo_object_key VARCHAR(1024),
    ADD COLUMN logo_content_type VARCHAR(64),
    ADD COLUMN logo_thumbnail_object_key VARCHAR(1024),
    ADD COLUMN logo_thumbnail_content_type VARCHAR(64);
