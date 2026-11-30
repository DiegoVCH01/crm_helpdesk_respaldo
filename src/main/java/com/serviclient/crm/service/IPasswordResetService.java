package com.serviclient.crm.service;

/**
 * Contrato de servicio para el flujo de recuperación y restablecimiento de contraseña.
 */
public interface IPasswordResetService {

    /**
     * Genera un token de recuperación para el correo indicado y envía un enlace por correo.
     * Si el correo no existe o está inactivo, no revela información y finaliza silenciosamente.
     *
     * @param email   correo electrónico del usuario
     * @param baseUrl URL base de la aplicación (por ejemplo {@code https://crm-helpdesk.duckdns.org})
     */
    void solicitarRecuperacion(String email, String baseUrl);

    /**
     * Verifica si un token de recuperación existe, no ha sido usado y no ha expirado.
     *
     * @param rawToken token recibido en el enlace
     * @return {@code true} si el token es válido
     */
    boolean validarToken(String rawToken);

    /**
     * Restablece la contraseña del usuario asociado al token válido.
     *
     * @param rawToken          token de recuperación
     * @param nuevaPassword     nueva contraseña en texto plano
     * @param confirmarPassword confirmación de la nueva contraseña
     * @throws IllegalArgumentException si el token es inválido/expirado o las contraseñas no cumplen los requisitos
     */
    void restablecerPassword(String rawToken, String nuevaPassword, String confirmarPassword);
}
