package com.kainazi.one.shipping.storage;

import com.kainazi.one.web.ApiException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LocalFileLabelStorage implements LabelStorage {

    private final Path root;

    public LocalFileLabelStorage(@Value("${kainazi.shipping.storage-dir}") String storageDir) {
        this.root = Path.of(storageDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.root);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not create shipping label storage directory", ex);
        }
    }

    @Override
    public void store(UUID tenantId, String storageKey, byte[] content) {
        Path target = resolve(tenantId, storageKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException ex) {
            throw new ApiException(500, "Could not store shipping label");
        }
    }

    @Override
    public byte[] load(UUID tenantId, String storageKey) {
        Path target = resolve(tenantId, storageKey);
        try {
            if (!Files.exists(target)) {
                throw new ApiException(404, "Shipping label file not found");
            }
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new ApiException(500, "Could not read shipping label");
        }
    }

    @Override
    public void delete(UUID tenantId, String storageKey) {
        Path target = resolve(tenantId, storageKey);
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            throw new ApiException(500, "Could not delete shipping label");
        }
    }

    private Path resolve(UUID tenantId, String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..") || storageKey.contains("/") || storageKey.contains("\\")) {
            throw new ApiException(400, "Invalid storage key");
        }
        Path tenantDir = root.resolve(tenantId.toString()).normalize();
        Path target = tenantDir.resolve(storageKey).normalize();
        if (!target.startsWith(tenantDir)) {
            throw new ApiException(400, "Invalid storage key");
        }
        return target;
    }
}
