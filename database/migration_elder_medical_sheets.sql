-- Migration (MySQL 8.0): Lưu chỉ số trích xuất từ bệnh án (SpO2, Nhịp tim, Mạch) & file sheet (.xlsx) trên fake-gcs-server
ALTER TABLE elder_medical_attachments
    ADD COLUMN sheet_object_key VARCHAR(255) NULL AFTER file_size,
    ADD COLUMN extracted_spo2 DOUBLE NULL AFTER sheet_object_key,
    ADD COLUMN extracted_heart_rate INT NULL AFTER extracted_spo2,
    ADD COLUMN extracted_pulse INT NULL AFTER extracted_heart_rate,
    ADD COLUMN extracted_info_summary TEXT NULL AFTER extracted_pulse;
