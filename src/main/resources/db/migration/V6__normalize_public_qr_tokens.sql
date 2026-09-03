DO $$
DECLARE
    qr_row RECORD;
    candidate VARCHAR(10);
    alphabet CONSTANT TEXT := '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz';
    random_bytes BYTEA;
BEGIN
    FOR qr_row IN SELECT id FROM qr_codes ORDER BY id LOOP
        LOOP
            random_bytes := gen_random_bytes(10);
            SELECT string_agg(substr(alphabet, (get_byte(random_bytes, byte_index) % 62) + 1, 1), '' ORDER BY byte_index)
            INTO candidate
            FROM generate_series(0, 9) AS byte_index;
            EXIT WHEN NOT EXISTS (SELECT 1 FROM qr_codes WHERE public_token = candidate);
        END LOOP;
        UPDATE qr_codes SET public_token = candidate, updated_at = CURRENT_TIMESTAMP WHERE id = qr_row.id;
    END LOOP;
END $$;

ALTER TABLE qr_codes
    ADD CONSTRAINT qr_codes_public_token_format_check
    CHECK (public_token ~ '^[A-Za-z0-9]{10}$');
