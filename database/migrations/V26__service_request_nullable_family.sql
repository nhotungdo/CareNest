-- Allow service requests to be created/paid directly by standalone Elders (no linked family_member)
ALTER TABLE service_requests
    MODIFY COLUMN family_member_id CHAR(36) NULL;
