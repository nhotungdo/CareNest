SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;

-- Keep catalog IDs and booking snapshots. Existing unclassified custom services use DAILY_LIVING.
-- MySQL DDL commits before the data updates. Resume if a previous run already added the column.
SET @v12_ddl = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'service_catalog' AND column_name = 'service_group'
    ),
    'DO 0',
    'ALTER TABLE service_catalog ADD COLUMN service_group VARCHAR(30) NULL'
);
PREPARE v12_stmt FROM @v12_ddl;
EXECUTE v12_stmt;
DEALLOCATE PREPARE v12_stmt;

-- The catalog backfill intentionally updates rows by name and applies to every unclassified service.
SET @v12_safe_updates = @@SESSION.SQL_SAFE_UPDATES;
SET SESSION SQL_SAFE_UPDATES = 0;

-- Link existing services with a standard name to their saved UC33 preference key.
UPDATE service_catalog
SET preferred_job = CASE name
    WHEN 'Hỗ trợ vệ sinh cá nhân' THEN 'BATHING'
    WHEN 'Hỗ trợ ăn uống' THEN 'MEAL_ASSISTANCE'
    WHEN 'Hỗ trợ vận động và di chuyển' THEN 'MOBILITY_ASSISTANCE'
    WHEN 'Nhắc nhở uống thuốc' THEN 'MEDICATION_REMINDER'
    WHEN 'Dọn dẹp không gian sinh hoạt' THEN 'HOUSE_CLEANING'
    WHEN 'Chuẩn bị bữa ăn' THEN 'MEAL_PREPARATION'
    WHEN 'Đi chợ và mua nhu yếu phẩm' THEN 'GROCERY_SHOPPING'
    WHEN 'Đồng hành và trò chuyện' THEN 'COMPANIONSHIP'
    WHEN 'Hỗ trợ đi khám bệnh' THEN 'MEDICAL_ESCORT'
    WHEN 'Đồng hành đi dạo và đi chơi' THEN 'TRAVEL_COMPANION'
END
WHERE service_group IS NULL AND preferred_job IS NULL AND name IN (
    'Hỗ trợ vệ sinh cá nhân',
    'Hỗ trợ ăn uống',
    'Hỗ trợ vận động và di chuyển',
    'Nhắc nhở uống thuốc',
    'Dọn dẹp không gian sinh hoạt',
    'Chuẩn bị bữa ăn',
    'Đi chợ và mua nhu yếu phẩm',
    'Đồng hành và trò chuyện',
    'Hỗ trợ đi khám bệnh',
    'Đồng hành đi dạo và đi chơi'
);

UPDATE service_catalog
SET service_group = CASE COALESCE(preferred_job, code)
    WHEN 'BATHING' THEN 'PERSONAL_CARE'
    WHEN 'MEAL_ASSISTANCE' THEN 'PERSONAL_CARE'
    WHEN 'MOBILITY_ASSISTANCE' THEN 'PERSONAL_CARE'
    WHEN 'MEDICATION_REMINDER' THEN 'PERSONAL_CARE'
    WHEN 'COMPANIONSHIP' THEN 'EMOTIONAL_SUPPORT'
    WHEN 'MEDICAL_ESCORT' THEN 'OUTSIDE_SUPPORT'
    WHEN 'TRAVEL_COMPANION' THEN 'OUTSIDE_SUPPORT'
    ELSE 'DAILY_LIVING'
END
WHERE service_group IS NULL;

SET SESSION SQL_SAFE_UPDATES = @v12_safe_updates;

-- This ALTER is atomic. Skip it if a previous run already installed the constraints.
SET @v12_ddl = IF(
    EXISTS (
        SELECT 1 FROM information_schema.table_constraints
        WHERE constraint_schema = DATABASE() AND table_name = 'service_catalog'
          AND constraint_name = 'uq_catalog_group_name'
    ),
    'DO 0',
    'ALTER TABLE service_catalog
        MODIFY service_group VARCHAR(30) NOT NULL,
        ADD CONSTRAINT uq_catalog_group_name UNIQUE (service_group, name),
        ADD CONSTRAINT ck_catalog_group CHECK (service_group IN (''PERSONAL_CARE'', ''DAILY_LIVING'', ''EMOTIONAL_SUPPORT'', ''OUTSIDE_SUPPORT''))'
);
PREPARE v12_stmt FROM @v12_ddl;
EXECUTE v12_stmt;
DEALLOCATE PREPARE v12_stmt;

-- Bring the original UC32 demo fixture to the standard catalog price and duration.
-- Preserve its ID and any independently configured catalog entries.
UPDATE service_catalog
SET price_vnd = 60000, duration_minutes = 30,
    description = 'Hỗ trợ người cao tuổi ăn uống theo nhu cầu và hướng dẫn chăm sóc.'
WHERE id = '32000000-0000-0000-0000-000000000001' AND code = 'DEMO_MEAL'
  AND price_vnd = 180000 AND duration_minutes = 120 AND description = 'Dịch vụ mẫu cho UC-32';

INSERT INTO service_catalog
    (id, code, service_group, name, price_vnd, duration_minutes, description, required_skill, preferred_job, active)
SELECT UUID(), seed.code, seed.service_group, seed.name, seed.price_vnd, seed.duration_minutes,
    seed.description, seed.name, seed.code, TRUE
FROM (
    SELECT 'BATHING' AS code, 'PERSONAL_CARE' AS service_group, 'Hỗ trợ vệ sinh cá nhân' AS name, 100000 AS price_vnd, 60 AS duration_minutes, 'Hỗ trợ tắm rửa, thay quần áo và vệ sinh cá nhân thông thường.' AS description
    UNION ALL SELECT 'MEAL_ASSISTANCE', 'PERSONAL_CARE', 'Hỗ trợ ăn uống', 60000, 30, 'Hỗ trợ người cao tuổi ăn uống theo nhu cầu và hướng dẫn chăm sóc.'
    UNION ALL SELECT 'MOBILITY_ASSISTANCE', 'PERSONAL_CARE', 'Hỗ trợ vận động và di chuyển', 100000, 60, 'Hỗ trợ đi lại, vận động nhẹ và di chuyển an toàn.'
    UNION ALL SELECT 'MEDICATION_REMINDER', 'PERSONAL_CARE', 'Nhắc nhở uống thuốc', 50000, 30, 'Nhắc người cao tuổi uống thuốc theo lịch có sẵn, không tự kê đơn hoặc thay đổi liều lượng.'
    UNION ALL SELECT 'HOUSE_CLEANING', 'DAILY_LIVING', 'Dọn dẹp không gian sinh hoạt', 150000, 120, 'Hỗ trợ vệ sinh phòng ở và khu vực sinh hoạt.'
    UNION ALL SELECT 'MEAL_PREPARATION', 'DAILY_LIVING', 'Chuẩn bị bữa ăn', 90000, 60, 'Hỗ trợ chuẩn bị và nấu bữa ăn.'
    UNION ALL SELECT 'GROCERY_SHOPPING', 'DAILY_LIVING', 'Đi chợ và mua nhu yếu phẩm', 80000, 60, 'Hỗ trợ mua thực phẩm và đồ dùng thiết yếu, không bao gồm tiền mua hàng.'
    UNION ALL SELECT 'COMPANIONSHIP', 'EMOTIONAL_SUPPORT', 'Đồng hành và trò chuyện', 80000, 60, 'Trò chuyện, đọc sách và tham gia các hoạt động giải trí nhẹ nhàng.'
    UNION ALL SELECT 'MEDICAL_ESCORT', 'OUTSIDE_SUPPORT', 'Hỗ trợ đi khám bệnh', 250000, 180, 'Đồng hành khi đi khám, không bao gồm viện phí, thuốc và chi phí phương tiện.'
    UNION ALL SELECT 'TRAVEL_COMPANION', 'OUTSIDE_SUPPORT', 'Đồng hành đi dạo và đi chơi', 160000, 120, 'Hỗ trợ người cao tuổi tham gia các hoạt động bên ngoài phù hợp.'
) AS seed
WHERE NOT EXISTS (
    SELECT 1 FROM service_catalog AS existing
    WHERE existing.code = seed.code OR existing.preferred_job = seed.code
       OR (existing.service_group = seed.service_group AND existing.name = seed.name)
);
