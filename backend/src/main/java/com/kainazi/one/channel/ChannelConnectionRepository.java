package com.kainazi.one.channel;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChannelConnectionRepository extends JpaRepository<ChannelConnection, UUID> {

    Page<ChannelConnection> findByTenantId(UUID tenantId, Pageable pageable);

    Optional<ChannelConnection> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByTenantIdAndChannelTypeAndExternalAccountId(
            UUID tenantId, ChannelType channelType, String externalAccountId);

    boolean existsByTenantIdAndChannelTypeAndExternalAccountIdAndIdNot(
            UUID tenantId, ChannelType channelType, String externalAccountId, UUID id);
}
