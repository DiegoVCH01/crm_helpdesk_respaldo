package com.serviclient.crm;

import com.serviclient.crm.config.security.TwoFactorConstants;
import com.serviclient.crm.repository.UsuarioRepository;
import com.serviclient.crm.service.ITotpService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import org.springframework.security.test.context.support.WithUserDetails;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class SecurityAndAuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ITotpService totpService;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Test
    void testLoginAnonimoPermitido() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/login"))
                .andExpect(content().string(not(containsString("Credenciales Demo"))));
    }

    @Test
    void testRecuperacionPasswordRutasPublicas() throws Exception {
        mockMvc.perform(get("/olvide-password"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/olvide-password"));

        mockMvc.perform(post("/olvide-password")
                        .with(csrf())
                        .param("email", "noexiste@serviclient.com"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/olvide-password?sent=true"));

        mockMvc.perform(get("/olvide-password").param("sent", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/olvide-password"))
                .andExpect(content().string(containsString("El enlace expirará en 30 minutos.")))
                .andExpect(content().string(not(containsString("Enviar enlace de recuperación"))));

        mockMvc.perform(get("/restablecer-password").param("token", "token-invalido"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/restablecer-password"))
                .andExpect(model().attribute("tokenValido", false));
    }

    @Test
    void testRegistroWizardPasosPermitidos() throws Exception {
        mockMvc.perform(get("/registro/paso-1"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/registro-paso1"));

        mockMvc.perform(get("/registro/paso-2"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/registro-paso2"));

        mockMvc.perform(get("/registro/paso-3"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/registro-paso3"));
    }

    @Test
    void testLoginExitosoYFlujo2FA() throws Exception {
        try {
            // 1. Primer login sin 2FA configurado -> redirige a /2fa/configurar y aún no está autenticado
            MvcResult loginResult = mockMvc.perform(formLogin().user("email", "admin@serviclient.com").password("admin123"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/2fa/configurar"))
                    .andExpect(unauthenticated())
                    .andReturn();

            MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

            // Sin completar 2FA no puede acceder al dashboard
            mockMvc.perform(get("/dashboard").session(session))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));

            // 2. Renderiza QR en /2fa/configurar
            mockMvc.perform(get("/2fa/configurar").session(session))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/2fa-configurar"))
                    .andExpect(content().string(containsString("data:image/png;base64,")));

            String secreto = (String) session.getAttribute(TwoFactorConstants.PENDING_2FA_SETUP_SECRET);

            // Código inválido permanece en configuración
            mockMvc.perform(post("/2fa/configurar").session(session).with(csrf()).param("codigo", "000000"))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/2fa-configurar"))
                    .andExpect(model().attributeExists("errorMessage"));

            // Código válido activa 2FA y autentica hacia /dashboard
            String codigoValido = totpService.generarCodigoActual(secreto);
            mockMvc.perform(post("/2fa/configurar").session(session).with(csrf()).param("codigo", codigoValido))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/dashboard"))
                    .andExpect(authenticated().withUsername("admin@serviclient.com"));

            // 3. Siguiente login con 2FA ya configurado -> redirige a /2fa/verificar
            MvcResult segundoLogin = mockMvc.perform(formLogin().user("email", "admin@serviclient.com").password("admin123"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/2fa/verificar"))
                    .andExpect(unauthenticated())
                    .andReturn();

            MockHttpSession session2 = (MockHttpSession) segundoLogin.getRequest().getSession(false);

            mockMvc.perform(get("/2fa/verificar").session(session2))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/2fa-verificar"));

            // Código inválido rechazado
            mockMvc.perform(post("/2fa/verificar").session(session2).with(csrf()).param("codigo", "000000"))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/2fa-verificar"))
                    .andExpect(model().attributeExists("errorMessage"));

            // Código válido autentica
            String codigoValido2 = totpService.generarCodigoActual(secreto);
            mockMvc.perform(post("/2fa/verificar").session(session2).with(csrf()).param("codigo", codigoValido2))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/dashboard"))
                    .andExpect(authenticated().withUsername("admin@serviclient.com"));
        } finally {
            usuarioRepository.findByEmail("admin@serviclient.com").ifPresent(u -> {
                u.setTotpEnabled(false);
                u.setTotpSecret(null);
                usuarioRepository.save(u);
            });
        }
    }

    @Test
    void testLoginFallido() throws Exception {
        mockMvc.perform(formLogin().user("email", "admin@serviclient.com").password("clave_erronea"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error=true"))
                .andExpect(unauthenticated());
    }

    @Test
    @WithUserDetails(
        value = "admin@serviclient.com",
        userDetailsServiceBeanName = "customUserDetailsService")
    void testAccesoAClientesAutenticado() throws Exception {
        mockMvc.perform(get("/clientes"))
                .andExpect(status().isOk())
                .andExpect(view().name("clientes/index"))
                .andExpect(model().attributeExists("metricas", "clientesPage"));
    }

    @Test
    @WithUserDetails(
        value = "admin@serviclient.com",
        userDetailsServiceBeanName = "customUserDetailsService")
    void testAccesoATicketsAutenticado() throws Exception {
        mockMvc.perform(get("/tickets"))
                .andExpect(status().isOk())
                .andExpect(view().name("helpdesk/index"))
                .andExpect(model().attributeExists("metricas", "ticketsPage"));
    }

    @Test
    @WithUserDetails(
        value = "admin@serviclient.com",
        userDetailsServiceBeanName = "customUserDetailsService")
    void testAccesoARenovacionesAutenticado() throws Exception {
        mockMvc.perform(get("/renovaciones"))
                .andExpect(status().isOk())
                .andExpect(view().name("renovaciones/index"))
                .andExpect(model().attributeExists("metricas", "renovaciones"));
    }

    @Test
    @WithUserDetails(
        value = "admin@serviclient.com",
        userDetailsServiceBeanName = "customUserDetailsService")
    void testMiPerfilDatosPasswordYDesactivar2FA() throws Exception {
        var usuarioOriginal = usuarioRepository.findByEmail("admin@serviclient.com").orElseThrow();
        String nombreOrig = usuarioOriginal.getNombre();
        String apellidoOrig = usuarioOriginal.getApellido();
        String passwordHashOrig = usuarioOriginal.getPassword();

        try {
            // 1. Ver perfil (sin 2FA -> muestra QR para configurar)
            MvcResult perfilResult = mockMvc.perform(get("/perfil"))
                    .andExpect(status().isOk())
                    .andExpect(view().name("perfil/index"))
                    .andExpect(model().attributeExists("usuario", "qrDataUri", "secretoManual"))
                    .andReturn();

            MockHttpSession perfilSession = (MockHttpSession) perfilResult.getRequest().getSession(false);
            String secretoPerfil = (String) perfilSession.getAttribute("PROFILE_2FA_SETUP_SECRET");

            // 2. Actualizar nombre y apellido
            mockMvc.perform(post("/perfil/datos").session(perfilSession)
                            .with(csrf())
                            .param("nombre", "Carlos")
                            .param("apellido", "Mendoza"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/perfil"))
                    .andExpect(flash().attributeExists("successMessage"));

            var actualizado = usuarioRepository.findByEmail("admin@serviclient.com").orElseThrow();
            org.junit.jupiter.api.Assertions.assertEquals("Carlos", actualizado.getNombre());
            org.junit.jupiter.api.Assertions.assertEquals("Mendoza", actualizado.getApellido());

            // 3. Cambiar contraseña con clave actual incorrecta -> error
            mockMvc.perform(post("/perfil/password").session(perfilSession)
                            .with(csrf())
                            .param("passwordActual", "clave_incorrecta")
                            .param("nuevaPassword", "NuevaClave123")
                            .param("confirmarPassword", "NuevaClave123"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/perfil"))
                    .andExpect(flash().attributeExists("errorMessage"));

            // 4. Cambiar contraseña con clave actual correcta -> éxito
            mockMvc.perform(post("/perfil/password").session(perfilSession)
                            .with(csrf())
                            .param("passwordActual", "admin123")
                            .param("nuevaPassword", "NuevaClave123")
                            .param("confirmarPassword", "NuevaClave123"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/perfil"))
                    .andExpect(flash().attributeExists("successMessage"));

            // 5. Configurar 2FA desde Mi Perfil (código inválido -> error, código válido -> activo)
            mockMvc.perform(post("/perfil/activar-2fa").session(perfilSession)
                            .with(csrf())
                            .param("codigo", "000000"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/perfil"))
                    .andExpect(flash().attributeExists("errorMessage"));

            String codigoActivar = totpService.generarCodigoActual(secretoPerfil);
            mockMvc.perform(post("/perfil/activar-2fa").session(perfilSession)
                            .with(csrf())
                            .param("codigo", codigoActivar))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/perfil"))
                    .andExpect(flash().attributeExists("successMessage"));

            var con2fa = usuarioRepository.findByEmail("admin@serviclient.com").orElseThrow();
            org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(con2fa.getTotpEnabled()));

            // 6. Quitar 2FA usando código del autenticador (código inválido -> error, código válido -> desactivado)
            mockMvc.perform(post("/perfil/desactivar-2fa").session(perfilSession)
                            .with(csrf())
                            .param("codigo", "000000"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/perfil"))
                    .andExpect(flash().attributeExists("errorMessage"));

            String codigoDesactivar = totpService.generarCodigoActual(con2fa.getTotpSecret());
            mockMvc.perform(post("/perfil/desactivar-2fa").session(perfilSession)
                            .with(csrf())
                            .param("codigo", codigoDesactivar))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/perfil"))
                    .andExpect(flash().attributeExists("successMessage"));

            var sin2fa = usuarioRepository.findByEmail("admin@serviclient.com").orElseThrow();
            org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(sin2fa.getTotpEnabled()));
            org.junit.jupiter.api.Assertions.assertNull(sin2fa.getTotpSecret());
        } finally {
            usuarioRepository.findByEmail("admin@serviclient.com").ifPresent(u -> {
                u.setNombre(nombreOrig);
                u.setApellido(apellidoOrig);
                u.setPassword(passwordHashOrig);
                u.setTotpEnabled(false);
                u.setTotpSecret(null);
                usuarioRepository.save(u);
            });
        }
    }
}
