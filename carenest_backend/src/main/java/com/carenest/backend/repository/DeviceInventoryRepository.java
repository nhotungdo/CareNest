package com.carenest.backend.repository;

import com.carenest.backend.entity.DeviceInventory;
import com.carenest.backend.enums.DeviceInventoryStatus;
import com.carenest.backend.enums.DeviceInventoryType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceInventoryRepository extends JpaRepository<DeviceInventory, String> {
    List<DeviceInventory> findByDeviceTypeAndInventoryStatusOrderBySerialNumberAsc(
            DeviceInventoryType deviceType, DeviceInventoryStatus inventoryStatus);

    List<DeviceInventory> findAllByOrderByDeviceTypeAscSerialNumberAsc();

    Optional<DeviceInventory> findBySerialNumber(String serialNumber);

    long countByDeviceTypeAndInventoryStatus(
            DeviceInventoryType deviceType, DeviceInventoryStatus inventoryStatus);
}
