ALTER TABLE caregiver_docs
    ADD COLUMN storage_object_key VARCHAR(255) NULL AFTER file_content;
