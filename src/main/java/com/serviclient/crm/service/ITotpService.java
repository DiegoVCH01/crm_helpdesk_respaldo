package com.serviclient.crm.service;

/**
 * Servicio para la generación, representación QR y verificación de códigos TOTP
 * (Time-based One-Time Password, RFC 6238) compatibles con Google Authenticator.
 */
public interface ITotpService {

    /**
     * Genera un secreto aleatorio codificado en Base32 (160 bits).
     *
     * @return secreto Base32 sin relleno
     */
    String generarSecreto();

    /**
     * Construye el URI estándar {@code otpauth://totp/...} para aplicaciones autenticadoras.
     *
     * @param email   correo del usuario (identificador de cuenta)
     * @param secreto secreto Base32
     * @return URI {@code otpauth://} listo para codificar en QR
     */
    String construirOtpAuthUri(String email, String secreto);

    /**
     * Genera una imagen PNG en formato Data URI ({@code data:image/png;base64,...})
     * con el código QR correspondiente al URI {@code otpauth://}.
     *
     * @param otpAuthUri URI generado por {@link #construirOtpAuthUri(String, String)}
     * @return Data URI Base64 de la imagen PNG
     */
    String generarQrBase64(String otpAuthUri);

    /**
     * Verifica si un código de 6 dígitos ingresado por el usuario es válido para el
     * secreto dado dentro de la ventana temporal actual (±1 intervalo de 30s).
     *
     * @param secreto secreto Base32 del usuario
     * @param codigo  código numérico de 6 dígitos
     * @return {@code true} si el código es válido
     */
    boolean verificarCodigo(String secreto, String codigo);

    /**
     * Calcula el código TOTP de 6 dígitos para el instante actual.
     *
     * @param secreto secreto Base32
     * @return código de 6 dígitos con ceros a la izquierda
     */
    String generarCodigoActual(String secreto);
}
