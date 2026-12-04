package com.serviclient.crm.service;

import com.serviclient.crm.entity.PasswordResetToken;
import com.serviclient.crm.entity.Usuario;
import com.serviclient.crm.repository.PasswordResetTokenRepository;
import com.serviclient.crm.repository.UsuarioRepository;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Implementación del servicio de recuperación de contraseña mediante enlace de un solo uso por correo.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PasswordResetService implements IPasswordResetService {

    private static final int TOKEN_EXPIRATION_MINUTES = 30;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 72;

    private final UsuarioRepository usuarioRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${app.mail.from:no-reply@serviclient.com}")
    private String mailFrom;

    @Value("${app.mail.from-name:ServiClient CRM Helpdesk}")
    private String mailFromName;

    @Value("${app.mail.brevo.api-key:}")
    private String brevoApiKey;

    @Value("${app.mail.brevo.api-url:https://api.brevo.com/v3/smtp/email}")
    private String brevoApiUrl;

    @Override
    @Transactional
    public void solicitarRecuperacion(String email, String baseUrl) {
        if (email == null || email.isBlank()) {
            return;
        }

        Optional<Usuario> usuarioOpt = usuarioRepository.findByEmail(email.trim().toLowerCase());
        if (usuarioOpt.isEmpty()) {
            log.debug("Solicitud de recuperación para correo no registrado (respuesta neutra)");
            return;
        }

        Usuario usuario = usuarioOpt.get();
        if (!Boolean.TRUE.equals(usuario.getActivo())) {
            log.warn("Solicitud de recuperación ignorada para usuario inactivo: {}", usuario.getEmail());
            return;
        }

        tokenRepository.deleteByUsuarioId(usuario.getId());
        tokenRepository.flush();

        String rawToken = generarTokenSeguro();
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .tokenHash(hashSha256(rawToken))
                .usuario(usuario)
                .expiresAt(LocalDateTime.now().plusMinutes(TOKEN_EXPIRATION_MINUTES))
                .used(false)
                .build();
        tokenRepository.save(resetToken);

        String resetLink = baseUrl + "/restablecer-password?token=" + rawToken;
        enviarCorreoRecuperacion(usuario, resetLink);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean validarToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return false;
        }
        return tokenRepository.findByTokenHash(hashSha256(rawToken))
                .filter(t -> !Boolean.TRUE.equals(t.getUsed()) && !t.isExpired())
                .isPresent();
    }

    @Override
    @Transactional
    public void restablecerPassword(String rawToken, String nuevaPassword, String confirmarPassword) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("El enlace de recuperación no es válido.");
        }
        if (nuevaPassword == null || nuevaPassword.length() < MIN_PASSWORD_LENGTH || nuevaPassword.length() > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("La contraseña debe tener entre " + MIN_PASSWORD_LENGTH + " y " + MAX_PASSWORD_LENGTH + " caracteres.");
        }
        if (!nuevaPassword.equals(confirmarPassword)) {
            throw new IllegalArgumentException("Las contraseñas no coinciden.");
        }

        PasswordResetToken resetToken = tokenRepository.findByTokenHash(hashSha256(rawToken))
                .orElseThrow(() -> new IllegalArgumentException("El enlace de recuperación no es válido o ya fue utilizado."));

        if (Boolean.TRUE.equals(resetToken.getUsed()) || resetToken.isExpired()) {
            throw new IllegalArgumentException("El enlace de recuperación ha expirado o ya fue utilizado. Solicita uno nuevo.");
        }

        Usuario usuario = resetToken.getUsuario();
        usuario.setPassword(passwordEncoder.encode(nuevaPassword));
        usuario.setDebeCambiarPassword(false);
        usuario.setUpdatedAt(LocalDateTime.now());
        usuarioRepository.save(usuario);

        resetToken.setUsed(true);
        tokenRepository.save(resetToken);

        log.info("Contraseña restablecida exitosamente para el usuario: {}", usuario.getEmail());
    }

    private void enviarCorreoRecuperacion(Usuario usuario, String resetLink) {
        String nombre = usuario.getNombre() != null ? usuario.getNombre() : "usuario";
        String asunto = "ServiClient - Restablecer contraseña";
        String html = """
                <div style="font-family: Arial, sans-serif; max-width: 560px; margin: 0 auto; color: #0f172a;">
                  <h2 style="color: #4f46e5;">Restablecer tu contraseña</h2>
                  <p>Hola %s,</p>
                  <p>Recibimos una solicitud para restablecer la contraseña de tu cuenta en <strong>ServiClient CRM Helpdesk</strong>.</p>
                  <p style="margin: 24px 0;">
                    <a href="%s" style="background-color: #4f46e5; color: #ffffff; padding: 12px 22px; text-decoration: none; border-radius: 8px; font-weight: 600; display: inline-block;">
                      Restablecer contraseña
                    </a>
                  </p>
                  <p style="font-size: 13px; color: #475569;">
                    Este enlace expirará en %d minutos y solo puede utilizarse una vez.<br>
                    Si no realizaste esta solicitud, puedes ignorar este correo.
                  </p>
                </div>
                """.formatted(nombre, resetLink, TOKEN_EXPIRATION_MINUTES);

        if (brevoApiKey != null && !brevoApiKey.isBlank()) {
            enviarPorBrevoApi(usuario.getEmail(), nombre, asunto, html);
            return;
        }

        if (mailSender != null && mailHost != null && !mailHost.isBlank()) {
            try {
                MimeMessage message = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
                helper.setFrom(mailFrom);
                helper.setTo(usuario.getEmail());
                helper.setSubject(asunto);
                helper.setText(html, true);
                mailSender.send(message);
                log.info("Correo de recuperación enviado por SMTP a {}", usuario.getEmail());
            } catch (Exception ex) {
                log.error("Error al enviar correo SMTP de recuperación a {}: {}", usuario.getEmail(), ex.getMessage());
            }
            return;
        }

        log.warn("Ni BREVO_API_KEY ni MAIL_HOST están configurados. Enlace de recuperación generado para {}: {}",
                usuario.getEmail(), resetLink);
    }

    private void enviarPorBrevoApi(String toEmail, String toName, String subject, String htmlContent) {
        try {
            Map<String, Object> payload = Map.of(
                    "sender", Map.of("name", mailFromName, "email", mailFrom),
                    "to", List.of(Map.of("email", toEmail, "name", toName)),
                    "subject", subject,
                    "htmlContent", htmlContent
            );

            RestClient.create()
                    .post()
                    .uri(brevoApiUrl)
                    .header("api-key", brevoApiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

            log.info("Correo de recuperación enviado vía Brevo API a {}", toEmail);
        } catch (Exception ex) {
            log.error("Error al enviar correo vía Brevo API a {}: {}", toEmail, ex.getMessage());
        }
    }

    private String generarTokenSeguro() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashSha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
