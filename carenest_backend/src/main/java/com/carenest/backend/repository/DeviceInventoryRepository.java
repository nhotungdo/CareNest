package com.carenest.backend.repository;

import com.carenest.backend.entity.DeviceInventory;
import com.carenest.backend.enums.DeviceInventoryStatus;
import com.carenest.backend.enums.DeviceInventoryType;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface DeviceInventoryRepository extends JpaRepository<DeviceInventory, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<DeviceInventory> findByDeviceTypeAndInventoryStatusOrderBySerialNumberAsc(
            DeviceInventoryType deviceType, DeviceInventoryStatus inventoryStatus);

    List<DeviceInventory> findAllByOrderByDeviceTypeAscSerialNumberAsc();

    Optional<DeviceInventory> findBySerialNumber(String serialNumber);

    Optional<DeviceInventory> findFirstBySerialNumberIgnoreCase(String serialNumber);

    long countByDeviceTypeAndInventoryStatus(
            DeviceInventoryType deviceType, DeviceInventoryStatus inventoryStatus);
}
