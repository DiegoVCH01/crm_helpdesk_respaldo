package com.serviclient.crm.config.security;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

/**
 * Registra eventos de inicio de sesión (exitosos y fallidos) en el logger
 * dedicado {@code ACCESS_LOG}, cuya salida se escribe en
 * {@code access_log_serviclient.log}.
 */
@Component
public class LoginAccessLogger {

    private static final Logger ACCESS_LOG = LoggerFactory.getLogger("ACCESS_LOG");

    /**
     * Registra un inicio de sesión exitoso.
     *
     * @param portal         identificador del portal ({@code ADMIN} o {@code PORTAL_CLIENTE})
     * @param authentication objeto de autenticación resultante
     * @param request        solicitud HTTP entrante
     */
    public void logSuccess(String portal, Authentication authentication, HttpServletRequest request) {
        String usuario = authentication != null ? sanitize(authentication.getName()) : "desconocido";
        String roles = authentication != null
                ? authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .collect(Collectors.joining(","))
                : "";
        String ip = resolveClientIp(request);
        String userAgent = sanitize(request != null ? request.getHeader("User-Agent") : "");

        ACCESS_LOG.info("LOGIN_SUCCESS | portal={} | usuario={} | roles=[{}] | ip={} | ua=\"{}\"",
                portal, usuario, roles, ip, userAgent);
    }

    /**
     * Registra un intento fallido de inicio de sesión.
     *
     * @param portal    identificador del portal ({@code ADMIN} o {@code PORTAL_CLIENTE})
     * @param username  correo o usuario ingresado en el formulario
     * @param exception excepción de autenticación generada
     * @param request   solicitud HTTP entrante
     */
    public void logFailure(String portal, String username, AuthenticationException exception,
            HttpServletRequest request) {
        String usuario = sanitize(username);
        String motivo = exception != null ? sanitize(exception.getClass().getSimpleName()) : "UnknownError";
        String ip = resolveClientIp(request);
        String userAgent = sanitize(request != null ? request.getHeader("User-Agent") : "");

        ACCESS_LOG.warn("LOGIN_FAILURE | portal={} | usuario={} | motivo={} | ip={} | ua=\"{}\"",
                portal, usuario, motivo, ip, userAgent);
    }

    private String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "desconocida";
        }
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return sanitize(forwardedFor.split(",")[0].trim());
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return sanitize(realIp.trim());
        }
        return sanitize(request.getRemoteAddr());
    }

    private String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return "-";
        }
        return value.replaceAll("[\\r\\n\\t]", "_");
    }
}
