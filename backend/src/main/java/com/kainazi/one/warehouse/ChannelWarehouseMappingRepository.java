package com.kainazi.one.warehouse;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChannelWarehouseMappingRepository extends JpaRepository<ChannelWarehouseMapping, UUID> {

    List<ChannelWarehouseMapping> findByWarehouseIdAndTenantIdOrderByCreatedAtAsc(UUID warehouseId, UUID tenantId);

    Optional<ChannelWarehouseMapping> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByChannelConnectionIdAndExternalWarehouseId(UUID channelConnectionId, String externalWarehouseId);

    boolean existsByChannelConnectionIdAndExternalWarehouseIdAndIdNot(
            UUID channelConnectionId, String externalWarehouseId, UUID id);

    Optional<ChannelWarehouseMapping> findByTenantIdAndChannelConnectionIdAndExternalWarehouseIdAndStatus(
            UUID tenantId,
            UUID channelConnectionId,
            String externalWarehouseId,
            WarehouseMappingStatus status);

    long countByWarehouseIdAndTenantId(UUID warehouseId, UUID tenantId);

    @Query(
            """
            select m.warehouseId as warehouseId, count(m) as mappingCount
            from ChannelWarehouseMapping m
            where m.tenantId = :tenantId and m.warehouseId in :warehouseIds
            group by m.warehouseId
            """)
    List<WarehouseMappingCount> countByWarehouseIds(
            @Param("tenantId") UUID tenantId, @Param("warehouseIds") Collection<UUID> warehouseIds);

    interface WarehouseMappingCount {
        UUID getWarehouseId();

        long getMappingCount();
    }
}
