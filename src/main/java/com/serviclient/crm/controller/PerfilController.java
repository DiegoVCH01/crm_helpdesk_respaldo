package com.serviclient.crm.controller;

import com.serviclient.crm.config.security.CustomUserDetails;
import com.serviclient.crm.entity.Usuario;
import com.serviclient.crm.service.ITotpService;
import com.serviclient.crm.service.IUsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Controlador MVC para la gestión del perfil propio del usuario autenticado:
 * actualización de nombre y apellido, cambio de contraseña y desactivación de 2FA.
 */
@Controller
@RequestMapping("/perfil")
@RequiredArgsConstructor
public class PerfilController {

    private static final String PROFILE_2FA_SETUP_SECRET = "PROFILE_2FA_SETUP_SECRET";

    private final IUsuarioService usuarioService;
    private final ITotpService totpService;
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    /**
     * Muestra la vista de Mi Perfil con los datos del usuario autenticado y,
     * si aún no tiene 2FA activo, el código QR para configurarlo.
     *
     * @param userDetails principal autenticado actual
     * @param session     sesión HTTP para almacenar el secreto temporal de configuración 2FA
     * @param model       modelo Thymeleaf
     * @return vista {@code perfil/index}
     */
    @GetMapping
    public String verPerfil(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            HttpSession session,
            Model model) {
        Usuario usuario = usuarioService.obtenerPorId(userDetails.getId());
        model.addAttribute("usuario", usuario);
        model.addAttribute("pageTitle", "Mi Perfil");

        if (!Boolean.TRUE.equals(usuario.getTotpEnabled())) {
            String secreto = (String) session.getAttribute(PROFILE_2FA_SETUP_SECRET);
            if (secreto == null || secreto.isBlank()) {
                secreto = totpService.generarSecreto();
                session.setAttribute(PROFILE_2FA_SETUP_SECRET, secreto);
            }
            String otpAuthUri = totpService.construirOtpAuthUri(usuario.getEmail(), secreto);
            model.addAttribute("qrDataUri", totpService.generarQrBase64(otpAuthUri));
            model.addAttribute("secretoManual", secreto);
        } else {
            session.removeAttribute(PROFILE_2FA_SETUP_SECRET);
        }

        return "perfil/index";
    }

    /**
     * Actualiza el nombre y apellido del usuario autenticado y refresca su
     * {@link CustomUserDetails} en la sesión de Spring Security.
     *
     * @param userDetails        principal autenticado
     * @param nombre             nuevo nombre
     * @param apellido           nuevo apellido
     * @param request            solicitud HTTP
     * @param response           respuesta HTTP
     * @param redirectAttributes atributos flash para notificaciones
     * @return redirección a {@code /perfil}
     */
    @PostMapping("/datos")
    public String actualizarDatos(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestParam String nombre,
            @RequestParam String apellido,
            HttpServletRequest request,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes) {
        try {
            Usuario actualizado = usuarioService.actualizarPerfil(userDetails.getId(), nombre, apellido);
            refrescarPrincipal(actualizado, request, response);
            redirectAttributes.addFlashAttribute("successMessage", "Tus datos personales se actualizaron correctamente.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/perfil";
    }

    /**
     * Cambia la contraseña del usuario autenticado previa validación de su
     * contraseña actual.
     *
     * @param userDetails        principal autenticado
     * @param passwordActual     contraseña vigente del usuario
     * @param nuevaPassword      nueva contraseña (mínimo 8 caracteres)
     * @param confirmarPassword  confirmación de la nueva contraseña
     * @param request            solicitud HTTP
     * @param response           respuesta HTTP
     * @param redirectAttributes atributos flash para notificaciones
     * @return redirección a {@code /perfil}
     */
    @PostMapping("/password")
    public String cambiarPassword(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestParam String passwordActual,
            @RequestParam String nuevaPassword,
            @RequestParam String confirmarPassword,
            HttpServletRequest request,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes) {
        try {
            usuarioService.cambiarPasswordPerfil(
                    userDetails.getId(), passwordActual, nuevaPassword, confirmarPassword);
            Usuario actualizado = usuarioService.obtenerPorId(userDetails.getId());
            refrescarPrincipal(actualizado, request, response);
            redirectAttributes.addFlashAttribute("successMessage", "Tu contraseña se actualizó correctamente.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/perfil";
    }

    /**
     * Activa la autenticación en dos pasos (2FA) desde Mi Perfil validando el
     * código de 6 dígitos generado por Google Authenticator.
     *
     * @param userDetails        principal autenticado
     * @param codigo             código TOTP de 6 dígitos
     * @param session            sesión HTTP que contiene el secreto temporal
     * @param redirectAttributes atributos flash para notificaciones
     * @return redirección a {@code /perfil}
     */
    @PostMapping("/activar-2fa")
    public String activar2fa(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestParam String codigo,
            HttpSession session,
            RedirectAttributes redirectAttributes) {
        try {
            String secreto = (String) session.getAttribute(PROFILE_2FA_SETUP_SECRET);
            usuarioService.activarTotp(userDetails.getId(), secreto, codigo);
            session.removeAttribute(PROFILE_2FA_SETUP_SECRET);
            redirectAttributes.addFlashAttribute("successMessage",
                    "La autenticación en dos pasos (2FA) se activó correctamente.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/perfil";
    }

    /**
     * Desactiva el 2FA de la cuenta del usuario previa verificación de un código
     * válido actual de Google Authenticator.
     *
     * @param userDetails        principal autenticado
     * @param codigo             código TOTP de 6 dígitos vigente
     * @param redirectAttributes atributos flash para notificaciones
     * @return redirección a {@code /perfil}
     */
    @PostMapping("/desactivar-2fa")
    public String desactivar2fa(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestParam String codigo,
            RedirectAttributes redirectAttributes) {
        try {
            usuarioService.desactivarTotp(userDetails.getId(), codigo);
            redirectAttributes.addFlashAttribute("successMessage",
                    "La autenticación en dos pasos (2FA) fue desactivada. Puedes volver a configurarla aquí o en tu próximo inicio de sesión.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/perfil";
    }

    private void refrescarPrincipal(
            Usuario usuarioActualizado,
            HttpServletRequest request,
            HttpServletResponse response) {
        Authentication authActual = SecurityContextHolder.getContext().getAuthentication();
        CustomUserDetails nuevoPrincipal = new CustomUserDetails(usuarioActualizado);
        UsernamePasswordAuthenticationToken nuevaAuth = new UsernamePasswordAuthenticationToken(
                nuevoPrincipal,
                authActual != null ? authActual.getCredentials() : null,
                nuevoPrincipal.getAuthorities());
        if (authActual != null) {
            nuevaAuth.setDetails(authActual.getDetails());
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(nuevaAuth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }
}
