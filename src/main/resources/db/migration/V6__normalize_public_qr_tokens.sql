DO $$
DECLARE
    qr_row RECORD;
    candidate VARCHAR(10);
BEGIN
    FOR qr_row IN SELECT id FROM qr_codes ORDER BY id LOOP
        LOOP
            candidate := substring(encode(gen_random_bytes(8), 'hex') FROM 1 FOR 10);
            EXIT WHEN NOT EXISTS (SELECT 1 FROM qr_codes WHERE public_token = candidate);
        END LOOP;
        UPDATE qr_codes SET public_token = candidate, updated_at = CURRENT_TIMESTAMP WHERE id = qr_row.id;
    END LOOP;
END $$;

ALTER TABLE qr_codes
    ADD CONSTRAINT qr_codes_public_token_format_check
    CHECK (public_token ~ '^[A-Za-z0-9]{10}$');
