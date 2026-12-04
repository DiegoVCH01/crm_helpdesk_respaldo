package com.serviclient.crm.config.security;

/**
 * Constantes de atributos de sesión para el flujo de autenticación en dos factores (2FA).
 */
public final class TwoFactorConstants {

    public static final String PENDING_2FA_AUTH = "PENDING_2FA_AUTH";
    public static final String PENDING_2FA_SETUP_SECRET = "PENDING_2FA_SETUP_SECRET";

    private TwoFactorConstants() {
    }
}
