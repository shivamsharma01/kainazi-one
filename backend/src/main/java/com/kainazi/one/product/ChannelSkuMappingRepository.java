package com.kainazi.one.product;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChannelSkuMappingRepository extends JpaRepository<ChannelSkuMapping, UUID> {

    List<ChannelSkuMapping> findBySkuIdAndTenantIdOrderByCreatedAtAsc(UUID skuId, UUID tenantId);

    Optional<ChannelSkuMapping> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByChannelConnectionIdAndExternalSkuId(UUID channelConnectionId, String externalSkuId);

    boolean existsByChannelConnectionIdAndExternalSkuIdAndIdNot(UUID channelConnectionId, String externalSkuId, UUID id);

    Optional<ChannelSkuMapping> findByTenantIdAndChannelConnectionIdAndExternalSkuIdAndStatus(
            UUID tenantId, UUID channelConnectionId, String externalSkuId, MappingStatus status);
}
