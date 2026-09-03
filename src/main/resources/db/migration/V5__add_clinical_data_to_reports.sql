ALTER TABLE reports
    ADD COLUMN test_institution VARCHAR(200),
    ADD COLUMN test_period VARCHAR(100),
    ADD COLUMN subject_count VARCHAR(100),
    ADD COLUMN safety_result VARCHAR(100),
    ADD COLUMN efficacy_data TEXT;
