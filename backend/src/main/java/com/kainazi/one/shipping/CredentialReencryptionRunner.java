package com.kainazi.one.shipping;

import com.kainazi.one.security.SecuritySecretsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Optional startup hook controlled by {@code kainazi.secrets.reencrypt-on-startup}. Failures are
 * logged with counts only; the process continues so operators can inspect and resume.
 */
@Component
public class CredentialReencryptionRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CredentialReencryptionRunner.class);

    private final SecuritySecretsProperties secrets;
    private final CredentialReencryptionService reencryption;

    public CredentialReencryptionRunner(
            SecuritySecretsProperties secrets, CredentialReencryptionService reencryption) {
        this.secrets = secrets;
        this.reencryption = reencryption;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!secrets.isReencryptOnStartup()) {
            return;
        }
        log.info(
                "Credential re-encryption on startup enabled (active key id configured; values not logged)");
        CredentialReencryptionService.ReencryptSummary summary = reencryption.reencryptAll();
        if (!summary.migrationComplete()) {
            log.error(
                    "Credential re-encryption incomplete: failed={} remaining={}; leave previous key configured and re-run",
                    summary.channelFailed() + summary.courierFailed(),
                    summary.totalRemaining());
        } else {
            log.info(
                    "Credential re-encryption verified complete: no rows remain on a previous or legacy key");
        }
    }
}
