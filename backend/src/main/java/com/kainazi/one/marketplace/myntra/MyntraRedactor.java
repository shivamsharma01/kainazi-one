package com.kainazi.one.marketplace.myntra;

/** Removes known secret values from any text that might reach logs, errors or API responses. */
final class MyntraRedactor {

    private MyntraRedactor() {
    }

    static String redact(String text, MyntraCredentials credentials) {
        if (text == null || text.isEmpty() || credentials == null) {
            return text;
        }
        String result = text;
        for (String secret : new String[] {
            credentials.secretKey(), credentials.accessToken(), credentials.refreshToken(), credentials.callbackApiKey()
        }) {
            if (secret != null && secret.length() >= 4) {
                result = result.replace(secret, "****");
            }
        }
        return result;
    }
}
