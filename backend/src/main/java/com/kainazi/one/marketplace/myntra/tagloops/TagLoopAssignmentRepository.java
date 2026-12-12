package com.kainazi.one.marketplace.myntra.tagloops;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TagLoopAssignmentRepository extends JpaRepository<TagLoopAssignment, UUID> {

    List<TagLoopAssignment> findByTenantIdAndChannelConnectionIdAndTagLoopValueIn(
            UUID tenantId, UUID channelConnectionId, Collection<String> values);

    boolean existsByTenantIdAndChannelConnectionIdAndTagLoopValue(
            UUID tenantId, UUID channelConnectionId, String tagLoopValue);

    boolean existsByTenantIdAndChannelConnectionIdAndPackLogId(
            UUID tenantId, UUID channelConnectionId, String packLogId);
}
