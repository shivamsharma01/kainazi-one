package com.kainazi.one.channel;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChannelConnectionRepository extends JpaRepository<ChannelConnection, UUID> {

    Page<ChannelConnection> findByTenantId(UUID tenantId, Pageable pageable);

    Optional<ChannelConnection> findByIdAndTenantId(UUID id, UUID tenantId);

    @Query(
            """
            SELECT c.id FROM ChannelConnection c
            WHERE c.tenantId = :tenantId AND c.channelType = :channelType
            """)
    List<UUID> findIdsByTenantIdAndChannelType(
            @Param("tenantId") UUID tenantId, @Param("channelType") ChannelType channelType);

    boolean existsByTenantIdAndChannelTypeAndExternalAccountId(
            UUID tenantId, ChannelType channelType, String externalAccountId);

    boolean existsByTenantIdAndChannelTypeAndExternalAccountIdAndIdNot(
            UUID tenantId, ChannelType channelType, String externalAccountId, UUID id);

    @Query(
            """
            SELECT c FROM ChannelConnection c
            WHERE c.credentialsCiphertext IS NOT NULL AND c.credentialsCiphertext <> ''
            """)
    List<ChannelConnection> findAllWithCredentials();
}
