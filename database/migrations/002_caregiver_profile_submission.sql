ALTER TABLE caregivers
    ADD COLUMN experience_years INT NULL,
    ADD COLUMN submitted_at DATETIME NULL;

ALTER TABLE caregiver_docs
    ADD COLUMN file_content LONGBLOB NULL;
