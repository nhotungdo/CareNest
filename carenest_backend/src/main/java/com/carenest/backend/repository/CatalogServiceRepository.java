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
    long countByActive(boolean active);
    boolean existsByCode(String code);
    boolean existsByServiceGroupAndNameAndIdNot(CaregiverSpecialtyGroup serviceGroup, String name, String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from CatalogService s where s.id = :id")
    Optional<CatalogService> findForUpdate(@Param("id") String id);
}
