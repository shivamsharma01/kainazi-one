package com.kainazi.one.shipping.storage;

import java.util.UUID;

public interface LabelStorage {

    void store(UUID tenantId, String storageKey, byte[] content);

    byte[] load(UUID tenantId, String storageKey);

    void delete(UUID tenantId, String storageKey);
}
