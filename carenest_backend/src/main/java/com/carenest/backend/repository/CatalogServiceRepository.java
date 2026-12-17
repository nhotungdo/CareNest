package com.carenest.backend.repository;

import com.carenest.backend.entity.CatalogService;
import com.carenest.backend.enums.CaregiverSpecialtyGroup;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CatalogServiceRepository extends JpaRepository<CatalogService, String> {
    @Query("""
            select s from CatalogService s
            where (:serviceGroup is null or s.serviceGroup = :serviceGroup)
              and (:active is null or s.active = :active)
              and (:name = '' or locate(lower(:name), lower(s.name)) > 0)
            """)
    Page<CatalogService> search(@Param("name") String name,
            @Param("serviceGroup") CaregiverSpecialtyGroup serviceGroup, @Param("active") Boolean active,
            Pageable page);

    List<CatalogService> findAllByOrderByNameAscCodeAsc();
    List<CatalogService> findAllByActiveTrueOrderByNameAscCodeAsc();
    Optional<CatalogService> findByCodeAndActiveTrue(String code);

    List<CatalogService> findAllByNameAndActiveTrue(String name);

    default Optional<CatalogService> resolveRequestService(String name) {
        if (name == null) return Optional.empty();
        String code = switch (name) {
            case "Tắm rửa & vệ sinh cá nhân", "Hỗ trợ vệ sinh cá nhân" -> "BATHING";
            case "Dọn dẹp nhà cửa", "Dọn dẹp không gian sinh hoạt", "UC30 - Dọn dẹp nhà cửa" -> "HOUSE_CLEANING";
            case "Nấu ăn & dinh dưỡng", "Chuẩn bị bữa ăn" -> "MEAL_PREPARATION";
            case "Đưa đi khám bệnh", "Hỗ trợ đi khám bệnh" -> "MEDICAL_ESCORT";
            case "Xoa bóp & hỗ trợ vận động", "Hỗ trợ vận động và di chuyển" -> "MOBILITY_ASSISTANCE";
            case "Hỗ trợ ăn uống", "UC30 - Hỗ trợ ăn uống" -> "MEAL_ASSISTANCE";
            case "Đi chợ và mua nhu yếu phẩm" -> "GROCERY_SHOPPING";
            case "Nhắc nhở uống thuốc" -> "MEDICATION_REMINDER";
            case "Đồng hành và trò chuyện" -> "COMPANIONSHIP";
            case "Đồng hành đi dạo và đi chơi" -> "TRAVEL_COMPANION";
            default -> null;
        };
        if (code != null) return findByCodeAndActiveTrue(code);
        var matches = findAllByNameAndActiveTrue(name);
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }

    long countByActive(boolean active);
    boolean existsByCode(String code);
    boolean existsByServiceGroupAndNameAndIdNot(CaregiverSpecialtyGroup serviceGroup, String name, String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from CatalogService s where s.id = :id")
    Optional<CatalogService> findForUpdate(@Param("id") String id);
}
