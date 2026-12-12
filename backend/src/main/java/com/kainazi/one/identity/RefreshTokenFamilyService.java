package com.kainazi.one.identity;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Commits family-wide revocation independently so a subsequent 401 does not roll it back.
 */
@Service
public class RefreshTokenFamilyService {

    private final RefreshTokenRepository refreshTokens;

    public RefreshTokenFamilyService(RefreshTokenRepository refreshTokens) {
        this.refreshTokens = refreshTokens;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int revokeFamilyNow(UUID familyId) {
        return refreshTokens.revokeFamily(familyId, Instant.now());
    }
}
