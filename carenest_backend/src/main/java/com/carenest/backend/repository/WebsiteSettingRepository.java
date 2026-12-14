package com.carenest.backend.repository;

import com.carenest.backend.entity.WebsiteSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WebsiteSettingRepository extends JpaRepository<WebsiteSetting, String> {
}
