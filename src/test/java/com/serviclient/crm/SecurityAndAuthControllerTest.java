package com.serviclient.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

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
    void testLoginExitoso() throws Exception {
        mockMvc.perform(formLogin().user("email", "admin@serviclient.com").password("admin123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andExpect(authenticated().withUsername("admin@serviclient.com"));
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
}
