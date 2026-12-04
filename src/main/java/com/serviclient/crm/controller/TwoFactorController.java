package com.serviclient.crm.controller;

import com.serviclient.crm.config.security.CustomUserDetails;
import com.serviclient.crm.config.security.LoginAccessLogger;
import com.serviclient.crm.config.security.TwoFactorConstants;
import com.serviclient.crm.entity.Usuario;
import com.serviclient.crm.repository.UsuarioRepository;
import com.serviclient.crm.service.ITotpService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Controlador MVC para la configuración y verificación de segundo factor (2FA)
 * mediante TOTP (Google Authenticator).
 */
@Controller
@RequestMapping("/2fa")
@RequiredArgsConstructor
public class TwoFactorController {

    private final ITotpService totpService;
    private final UsuarioRepository usuarioRepository;
    private final LoginAccessLogger loginAccessLogger;
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    /**
     * Muestra la pantalla de configuración inicial de 2FA con el código QR
     * para vincular Google Authenticator.
     *
     * @param session sesión HTTP con la autenticación pendiente de 2FA
     * @param model   modelo Thymeleaf para pasar el QR Base64 y la clave manual
     * @return vista {@code auth/2fa-configurar} o redirección según estado
     */
    @GetMapping("/configurar")
    public String mostrarConfiguracion(HttpSession session, Model model) {
        Authentication pendingAuth = obtenerAutenticacionPendiente(session);
        if (pendingAuth == null) {
            return "redirect:/login";
        }

        Usuario usuario = obtenerUsuario(pendingAuth);
        if (usuario == null) {
            limpiarSesion2fa(session);
            return "redirect:/login";
        }

        if (tieneTotpActivo(usuario)) {
            return "redirect:/2fa/verificar";
        }

        String secreto = (String) session.getAttribute(TwoFactorConstants.PENDING_2FA_SETUP_SECRET);
        if (secreto == null || secreto.isBlank()) {
            secreto = totpService.generarSecreto();
            session.setAttribute(TwoFactorConstants.PENDING_2FA_SETUP_SECRET, secreto);
        }

        cargarModeloConfiguracion(model, usuario.getEmail(), secreto);
        return "auth/2fa-configurar";
    }

    /**
     * Valida el primer código TOTP generado por Google Authenticator, activa
     * el 2FA en la cuenta del usuario y completa su inicio de sesión.
     *
     * @param codigo   código de 6 dígitos ingresado por el usuario
     * @param session  sesión HTTP con el secreto temporal y autenticación pendiente
     * @param request  solicitud HTTP entrante
     * @param response respuesta HTTP saliente
     * @param model    modelo Thymeleaf para mensajes de error
     * @return redirección a {@code /dashboard} si es válido, o vista de configuración
     */
    @PostMapping("/configurar")
    public String confirmarConfiguracion(
            @RequestParam("codigo") String codigo,
            HttpSession session,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model) {
        Authentication pendingAuth = obtenerAutenticacionPendiente(session);
        String secreto = (String) session.getAttribute(TwoFactorConstants.PENDING_2FA_SETUP_SECRET);
        if (pendingAuth == null || secreto == null || secreto.isBlank()) {
            limpiarSesion2fa(session);
            return "redirect:/login";
        }

        Usuario usuario = obtenerUsuario(pendingAuth);
        if (usuario == null) {
            limpiarSesion2fa(session);
            return "redirect:/login";
        }

        if (!totpService.verificarCodigo(secreto, codigo)) {
            cargarModeloConfiguracion(model, usuario.getEmail(), secreto);
            model.addAttribute("errorMessage",
                    "El código ingresado es incorrecto o ha expirado. Verifica e inténtalo nuevamente.");
            return "auth/2fa-configurar";
        }

        usuario.setTotpSecret(secreto);
        usuario.setTotpEnabled(true);
        usuarioRepository.save(usuario);

        completarLogin(pendingAuth, session, request, response);
        return "redirect:/dashboard";
    }

    /**
     * Muestra el formulario de verificación de 2FA para usuarios que ya tienen
     * Google Authenticator configurado.
     *
     * @param session sesión HTTP con la autenticación pendiente
     * @param model   modelo Thymeleaf con el correo del usuario
     * @return vista {@code auth/2fa-verificar} o redirección según estado
     */
    @GetMapping("/verificar")
    public String mostrarVerificacion(HttpSession session, Model model) {
        Authentication pendingAuth = obtenerAutenticacionPendiente(session);
        if (pendingAuth == null) {
            return "redirect:/login";
        }

        Usuario usuario = obtenerUsuario(pendingAuth);
        if (usuario == null) {
            limpiarSesion2fa(session);
            return "redirect:/login";
        }

        if (!tieneTotpActivo(usuario)) {
            return "redirect:/2fa/configurar";
        }

        model.addAttribute("email", usuario.getEmail());
        return "auth/2fa-verificar";
    }

    /**
     * Valida el código TOTP de 6 dígitos ingresado y completa el inicio de sesión
     * registrando el evento en el log de accesos.
     *
     * @param codigo   código de 6 dígitos de Google Authenticator
     * @param session  sesión HTTP con la autenticación pendiente
     * @param request  solicitud HTTP entrante
     * @param response respuesta HTTP saliente
     * @param model    modelo Thymeleaf para mensajes de error
     * @return redirección a {@code /dashboard} si es válido, o vista de verificación
     */
    @PostMapping("/verificar")
    public String verificarCodigo(
            @RequestParam("codigo") String codigo,
            HttpSession session,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model) {
        Authentication pendingAuth = obtenerAutenticacionPendiente(session);
        if (pendingAuth == null) {
            return "redirect:/login";
        }

        Usuario usuario = obtenerUsuario(pendingAuth);
        if (usuario == null) {
            limpiarSesion2fa(session);
            return "redirect:/login";
        }

        if (!tieneTotpActivo(usuario)) {
            return "redirect:/2fa/configurar";
        }

        if (!totpService.verificarCodigo(usuario.getTotpSecret(), codigo)) {
            loginAccessLogger.logFailure("ADMIN_2FA", usuario.getEmail(),
                    new BadCredentialsException("Código 2FA inválido"), request);
            model.addAttribute("email", usuario.getEmail());
            model.addAttribute("errorMessage", "Código de verificación incorrecto o expirado.");
            return "auth/2fa-verificar";
        }

        completarLogin(pendingAuth, session, request, response);
        return "redirect:/dashboard";
    }

    /**
     * Cancela el flujo pendiente de 2FA limpiando los atributos temporales de sesión
     * y redirige al login principal.
     *
     * @param session sesión HTTP actual
     * @return redirección a {@code /login}
     */
    @GetMapping("/cancelar")
    public String cancelar(HttpSession session) {
        limpiarSesion2fa(session);
        return "redirect:/login";
    }

    private void cargarModeloConfiguracion(Model model, String email, String secreto) {
        String otpAuthUri = totpService.construirOtpAuthUri(email, secreto);
        model.addAttribute("qrDataUri", totpService.generarQrBase64(otpAuthUri));
        model.addAttribute("secretoManual", secreto);
        model.addAttribute("email", email);
    }

    private void completarLogin(
            Authentication pendingAuth,
            HttpSession session,
            HttpServletRequest request,
            HttpServletResponse response) {
        limpiarSesion2fa(session);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(pendingAuth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        loginAccessLogger.logSuccess("ADMIN", pendingAuth, request);
    }

    private Authentication obtenerAutenticacionPendiente(HttpSession session) {
        if (session == null) {
            return null;
        }
        Object attr = session.getAttribute(TwoFactorConstants.PENDING_2FA_AUTH);
        if (attr instanceof Authentication auth && auth.getPrincipal() instanceof CustomUserDetails) {
            return auth;
        }
        return null;
    }

    private Usuario obtenerUsuario(Authentication auth) {
        if (auth.getPrincipal() instanceof CustomUserDetails principal) {
            return usuarioRepository.findById(principal.getId()).orElse(null);
        }
        return null;
    }

    private boolean tieneTotpActivo(Usuario usuario) {
        return Boolean.TRUE.equals(usuario.getTotpEnabled())
                && usuario.getTotpSecret() != null
                && !usuario.getTotpSecret().isBlank();
    }

    private void limpiarSesion2fa(HttpSession session) {
        if (session != null) {
            session.removeAttribute(TwoFactorConstants.PENDING_2FA_AUTH);
            session.removeAttribute(TwoFactorConstants.PENDING_2FA_SETUP_SECRET);
        }
    }
}
