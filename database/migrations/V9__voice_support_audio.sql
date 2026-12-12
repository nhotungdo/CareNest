-- =============================================================================
-- Migration V9: Lưu trữ âm thanh giọng nói thật cho Voice Support (UC-23)
-- =============================================================================

ALTER TABLE voice_support_messages
    ADD COLUMN audio_storage_path VARCHAR(500) NULL AFTER audio_duration_sec,
    ADD COLUMN audio_mime_type VARCHAR(64) NULL AFTER audio_storage_path,
    ADD COLUMN audio_size_bytes INT NULL AFTER audio_mime_type;
