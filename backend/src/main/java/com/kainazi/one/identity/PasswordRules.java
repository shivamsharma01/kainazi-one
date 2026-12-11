package com.kainazi.one.identity;

public final class PasswordRules {

    private PasswordRules() {
    }

    public static boolean isAcceptable(String password) {
        return password != null && password.length() >= 8 && password.length() <= 72 && !password.isBlank();
    }
}
