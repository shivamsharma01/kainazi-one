package com.kainazi.one.warehouse;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WarehouseRepository extends JpaRepository<Warehouse, UUID> {

    Optional<Warehouse> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Warehouse> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    boolean existsByTenantIdAndCode(UUID tenantId, String code);

    boolean existsByTenantIdAndCodeAndIdNot(UUID tenantId, String code, UUID id);

    Page<Warehouse> findByTenantId(UUID tenantId, Pageable pageable);

    Page<Warehouse> findByTenantIdAndStatus(UUID tenantId, WarehouseStatus status, Pageable pageable);

    @Query(
            """
            select w from Warehouse w
            where w.tenantId = :tenantId
              and (lower(w.name) like lower(concat('%', :query, '%'))
                   or lower(w.code) like lower(concat('%', :query, '%')))
            """)
    Page<Warehouse> searchByTenantId(@Param("tenantId") UUID tenantId, @Param("query") String query, Pageable pageable);

    @Query(
            """
            select w from Warehouse w
            where w.tenantId = :tenantId
              and w.status = :status
              and (lower(w.name) like lower(concat('%', :query, '%'))
                   or lower(w.code) like lower(concat('%', :query, '%')))
            """)
    Page<Warehouse> searchByTenantIdAndStatus(
            @Param("tenantId") UUID tenantId,
            @Param("status") WarehouseStatus status,
            @Param("query") String query,
            Pageable pageable);
}
