package com.serviclient.crm.integration;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.serviclient.crm.entity.Cliente;
import com.serviclient.crm.entity.EncuestaCsat;
import com.serviclient.crm.entity.Ticket;
import com.serviclient.crm.entity.TicketHistorial;
import com.serviclient.crm.entity.TicketMensaje;
import com.serviclient.crm.entity.Usuario;
import com.serviclient.crm.entity.enums.EstadoEncuestaCsat;
import com.serviclient.crm.entity.enums.EstadoTicket;
import com.serviclient.crm.entity.enums.PrioridadTicket;
import com.serviclient.crm.entity.enums.TipoMensajeTicket;
import com.serviclient.crm.repository.ClienteRepository;
import com.serviclient.crm.repository.EncuestaCsatRepository;
import com.serviclient.crm.repository.TicketHistorialRepository;
import com.serviclient.crm.repository.TicketMensajeRepository;
import com.serviclient.crm.repository.TicketRepository;
import com.serviclient.crm.repository.UsuarioRepository;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.method.HandlerMethod;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("dev")
// Descomenta la siguiente linea si deseas mostrar en vivo las sentencias SQL reales de Hibernate:
@org.springframework.test.context.TestPropertySource(properties = "spring.jpa.show-sql=true")
@Epic("ServiClient CRM Helpdesk")
@DisplayName("Pruebas de Integración - Ciclo de Vida de Mesa de Ayuda (Tickets)")
class TicketIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private TicketMensajeRepository ticketMensajeRepository;
    @Autowired private TicketHistorialRepository ticketHistorialRepository;
    @Autowired private EncuestaCsatRepository encuestaCsatRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private TransactionTemplate transactionTemplate;

    @Test
    @DisplayName("Debe crear ticket, calcular SLA, responder, cerrar y generar encuesta CSAT en BD")
    @Feature("Gestión de tickets")
    @Story("Ciclo completo de atención")
    @Severity(SeverityLevel.CRITICAL)
    @Description("Verifica el flujo integrado de atención de un ticket: creación, cálculo de SLA, "
            + "consulta del detalle, respuesta pública del agente, cierre, registro del historial "
            + "y generación de una encuesta CSAT pendiente en la base de datos H2.")
    @WithUserDetails(
            value = "admin@serviclient.com",
            userDetailsServiceBeanName = "customUserDetailsService")
    void debeEjecutarCicloCompletoDeTicketConSlaMensajesYCierreCsat() throws Exception {
        System.out.println("\n======================================================================");
        System.out.println(" PRUEBA DE INTEGRACION 1: CICLO DE VIDA COMPLETO DE TICKET");
        System.out.println("======================================================================");

        // 1. Preparación: recuperar un cliente semilla de la empresa del administrador.
        Long clienteId = Allure.step("1. Preparación de datos de prueba", () ->
                transactionTemplate.execute(status -> {
                    Usuario admin = usuarioRepository.findByEmail("admin@serviclient.com")
                            .orElseThrow(() -> new IllegalStateException(
                                    "No existe admin@serviclient.com en H2"));

                    Long empresaId = admin.getEmpresa().getId();
                    List<Cliente> clientes = clienteRepository.findByEmpresaId(empresaId);

                    assertFalse(clientes.isEmpty(),
                            "Debe existir al menos un cliente semilla para la empresa");

                    Cliente cliente = clientes.get(0);

                    System.out.println("[SETUP] Usuario autenticado: " + admin.getEmail()
                            + " (Empresa ID=" + empresaId + ")");
                    System.out.println("[SETUP] Cliente seleccionado en H2: "
                            + cliente.getNombreComercial() + " (ID=" + cliente.getId() + ")");

                    Allure.addAttachment(
                            "Datos de preparación",
                            "text/plain",
                            "Base de datos: H2 (perfil dev)\n"
                                    + "Empresa ID: " + empresaId + "\n"
                                    + "Cliente de prueba ID: " + cliente.getId() + "\n"
                                    + "Usuario de prueba: administrador autenticado");

                    return cliente.getId();
                }));

        Long ticketId = null;

        String asunto = "Falla de integracion en facturacion electronica";
        String descripcion = "Error 500 al emitir comprobantes desde el modulo principal.";
        String respuestaAgente = "Estamos revisando los logs del servicio de facturacion.";

        try {
            // 2. Crear el ticket y verificar su persistencia, estado inicial, prioridad y SLA.
            ticketId = Allure.step("2. Crear ticket y validar datos iniciales", () -> {
                System.out.println("\n[PASO 1] Enviando POST /tickets (con token CSRF y prioridad ALTA)...");

                MvcResult createResult = mockMvc.perform(post("/tickets")
                                .with(csrf())
                                .param("clienteId", String.valueOf(clienteId))
                                .param("asunto", asunto)
                                .param("descripcion", descripcion)
                                .param("categoria", "SOPORTE_TECNICO")
                                .param("prioridad", "ALTA"))
                        .andExpect(status().is3xxRedirection())
                        .andExpect(redirectedUrlPattern("/tickets/*"))
                        .andExpect(flash().attributeExists("successMessage"))
                        .andReturn();

                imprimirHandler(createResult);

                String redirectedUrl = createResult.getResponse().getRedirectedUrl();
                assertNotNull(redirectedUrl,
                        "Debe devolver URL de redirección al detalle del ticket");

                Long nuevoTicketId = Long.parseLong(
                        redirectedUrl.substring(redirectedUrl.lastIndexOf('/') + 1));

                Ticket ticketCreado = ticketRepository.findById(nuevoTicketId)
                        .orElseThrow(() -> new AssertionError("El ticket no se persistió en la BD"));

                // Validaciones del ticket recién creado.
                assertTrue(ticketCreado.getNumeroTicket().startsWith("TK-"),
                        "El código debe iniciar con TK-");
                assertEquals(asunto, ticketCreado.getAsunto());
                assertEquals(EstadoTicket.ABIERTO, ticketCreado.getEstado());
                assertEquals(PrioridadTicket.ALTA, ticketCreado.getPrioridad());

                // Validaciones de los tiempos SLA.
                assertNotNull(ticketCreado.getSlaRespuestaLimite(),
                        "Debe calcular SLA de primera respuesta");
                assertNotNull(ticketCreado.getSlaResolucionLimite(),
                        "Debe calcular SLA de resolución");
                assertTrue(ticketCreado.getSlaResolucionLimite().isAfter(ticketCreado.getCreatedAt()),
                        "El SLA de resolución debe ser posterior a la fecha de creación");
                assertNull(ticketCreado.getFechaPrimeraRespuesta(),
                        "Aún no debe tener primera respuesta");

                // Validaciones del mensaje inicial.
                List<TicketMensaje> mensajesIniciales =
                        ticketMensajeRepository.findByTicketIdOrderByCreatedAtAsc(nuevoTicketId);

                assertEquals(1, mensajesIniciales.size(), "Debe existir el mensaje inicial");
                assertEquals(descripcion, mensajesIniciales.get(0).getMensaje());
                assertFalse(Boolean.TRUE.equals(mensajesIniciales.get(0).getEsInterno()));

                // Validación del historial de auditoría.
                List<TicketHistorial> historialInicial =
                        ticketHistorialRepository.findByTicketIdOrderByCreatedAtDesc(nuevoTicketId);

                assertTrue(
                        historialInicial.stream().anyMatch(h -> "CREACION".equals(h.getTipoEvento())),
                        "Debe existir evento CREACION en el historial");

                System.out.println("  [OK] HTTP " + createResult.getResponse().getStatus()
                        + " -> Redireccion a " + redirectedUrl);
                System.out.println("  [BD] Ticket guardado: ID=" + ticketCreado.getId()
                        + " | Codigo=" + ticketCreado.getNumeroTicket()
                        + " | Estado=" + ticketCreado.getEstado()
                        + " | Prioridad=" + ticketCreado.getPrioridad());
                System.out.println("  [BD] SLA 1ra Respuesta: " + ticketCreado.getSlaRespuestaLimite()
                        + " | SLA Resolucion: " + ticketCreado.getSlaResolucionLimite());
                System.out.println("  [BD] Mensajes: " + mensajesIniciales.size()
                        + " | Eventos en historial: "
                        + historialInicial.stream().map(TicketHistorial::getTipoEvento).toList());

                Allure.addAttachment(
                        "Resultado de creación y validación inicial",
                        "text/plain",
                        "Solicitud: POST /tickets\n"
                                + "HTTP: " + createResult.getResponse().getStatus() + "\n"
                                + "Ticket ID: " + ticketCreado.getId() + "\n"
                                + "Código: " + ticketCreado.getNumeroTicket() + "\n"
                                + "Estado inicial: " + ticketCreado.getEstado() + "\n"
                                + "Prioridad: " + ticketCreado.getPrioridad() + "\n"
                                + "SLA primera respuesta: " + ticketCreado.getSlaRespuestaLimite() + "\n"
                                + "SLA resolución: " + ticketCreado.getSlaResolucionLimite() + "\n"
                                + "Mensajes iniciales: " + mensajesIniciales.size() + "\n"
                                + "Historial: "
                                + historialInicial.stream().map(TicketHistorial::getTipoEvento).toList());

                return nuevoTicketId;
            });

            // Variable final para utilizar el identificador dentro de los pasos lambda.
            final Long idTicket = ticketId;

            // 3. Consultar el detalle y comprobar la respuesta del controlador.
            Allure.step("3. Consultar el detalle del ticket", () -> {
                System.out.println("\n[PASO 2] Enviando GET /tickets/" + idTicket + "...");

                MvcResult detalleResult = mockMvc.perform(get("/tickets/{id}", idTicket))
                        .andExpect(status().isOk())
                        .andExpect(view().name("helpdesk/detalle"))
                        .andExpect(model().attributeExists(
                                "ticket", "agentes", "estados", "prioridades"))
                        .andReturn();

                imprimirHandler(detalleResult);

                String vista = detalleResult.getModelAndView().getViewName();

                System.out.println("  [OK] HTTP " + detalleResult.getResponse().getStatus()
                        + " | Vista renderizada: " + vista);

                Allure.addAttachment(
                        "Resultado de consulta del ticket",
                        "text/plain",
                        "Solicitud: GET /tickets/" + idTicket + "\n"
                                + "HTTP: " + detalleResult.getResponse().getStatus() + "\n"
                                + "Vista: " + vista + "\n"
                                + "Atributos verificados: ticket, agentes, estados y prioridades");
            });

            // 4. Registrar la primera respuesta pública y comprobar el cambio de estado.
            Allure.step("4. Registrar primera respuesta del agente", () -> {
                System.out.println("\n[PASO 3] Enviando POST /tickets/" + idTicket
                        + "/mensajes (respuesta publica)...");

                MvcResult mensajeResult = mockMvc.perform(post("/tickets/{id}/mensajes", idTicket)
                                .with(csrf())
                                .param("contenido", respuestaAgente)
                                .param("esNotaInterna", "false"))
                        .andExpect(status().is3xxRedirection())
                        .andExpect(redirectedUrl("/tickets/" + idTicket))
                        .andExpect(flash().attributeExists("successMessage"))
                        .andReturn();

                imprimirHandler(mensajeResult);

                Ticket ticketRespondido = ticketRepository.findById(idTicket).orElseThrow();

                assertEquals(EstadoTicket.EN_PROCESO, ticketRespondido.getEstado(),
                        "La primera respuesta pública debe pasar el ticket a EN_PROCESO");
                assertNotNull(ticketRespondido.getFechaPrimeraRespuesta(),
                        "Debe registrarse la fecha de primera respuesta");

                List<TicketMensaje> mensajesTrasRespuesta =
                        ticketMensajeRepository.findByTicketIdOrderByCreatedAtAsc(idTicket);

                assertEquals(2, mensajesTrasRespuesta.size(),
                        "Deben existir 2 mensajes en el hilo");
                assertEquals(respuestaAgente, mensajesTrasRespuesta.get(1).getMensaje());
                assertEquals(TipoMensajeTicket.AGENTE, mensajesTrasRespuesta.get(1).getTipo());
                assertFalse(Boolean.TRUE.equals(mensajesTrasRespuesta.get(1).getEsInterno()));

                List<TicketHistorial> historialTrasRespuesta =
                        ticketHistorialRepository.findByTicketIdOrderByCreatedAtDesc(idTicket);

                assertTrue(
                        historialTrasRespuesta.stream()
                                .anyMatch(h -> "RESPUESTA".equals(h.getTipoEvento())),
                        "Debe existir evento RESPUESTA en el historial");

                System.out.println("  [OK] Transicion automatica de estado: ABIERTO -> "
                        + ticketRespondido.getEstado());
                System.out.println("  [BD] Fecha primera respuesta registrada: "
                        + ticketRespondido.getFechaPrimeraRespuesta());
                System.out.println("  [BD] Total mensajes en conversacion: "
                        + mensajesTrasRespuesta.size()
                        + " | Historial: "
                        + historialTrasRespuesta.stream().map(TicketHistorial::getTipoEvento).toList());

                Allure.addAttachment(
                        "Resultado de respuesta del agente",
                        "text/plain",
                        "Solicitud: POST /tickets/" + idTicket + "/mensajes\n"
                                + "HTTP: " + mensajeResult.getResponse().getStatus() + "\n"
                                + "Estado posterior: " + ticketRespondido.getEstado() + "\n"
                                + "Fecha primera respuesta: "
                                + ticketRespondido.getFechaPrimeraRespuesta() + "\n"
                                + "Mensajes en conversación: " + mensajesTrasRespuesta.size() + "\n"
                                + "Tipo del segundo mensaje: " + mensajesTrasRespuesta.get(1).getTipo() + "\n"
                                + "Evento RESPUESTA registrado: "
                                + historialTrasRespuesta.stream()
                                        .anyMatch(h -> "RESPUESTA".equals(h.getTipoEvento())));
            });

            // 5. Cerrar el ticket y verificar la generación de la encuesta CSAT.
            Allure.step("5. Cerrar ticket y verificar generación de encuesta CSAT", () -> {
                System.out.println("\n[PASO 4] Enviando POST /tickets/" + idTicket
                        + "/cerrar (enviarCsat=true)...");

                MvcResult cierreResult = mockMvc.perform(post("/tickets/{id}/cerrar", idTicket)
                                .with(csrf())
                                .param("enviarCsat", "true")
                                .param("comentarioCierre",
                                        "Incidencia resuelta y validada con el cliente."))
                        .andExpect(status().is3xxRedirection())
                        .andExpect(redirectedUrl("/tickets/" + idTicket))
                        .andExpect(flash().attributeExists("successMessage"))
                        .andReturn();

                imprimirHandler(cierreResult);

                Ticket ticketCerrado = ticketRepository.findById(idTicket).orElseThrow();

                assertEquals(EstadoTicket.CERRADO, ticketCerrado.getEstado());
                assertNotNull(ticketCerrado.getFechaResolucion(),
                        "Debe registrar fecha de resolución");
                assertNotNull(ticketCerrado.getFechaCierre(),
                        "Debe registrar fecha de cierre");

                List<TicketHistorial> historialFinal =
                        ticketHistorialRepository.findByTicketIdOrderByCreatedAtDesc(idTicket);

                assertTrue(
                        historialFinal.stream().anyMatch(h -> "CIERRE".equals(h.getTipoEvento())),
                        "Debe existir evento CIERRE en el historial");

                Optional<EncuestaCsat> encuestaOpt =
                        encuestaCsatRepository.findByTicketId(idTicket);

                assertTrue(encuestaOpt.isPresent(),
                        "Debe haberse generado una encuesta CSAT para el ticket");
                assertEquals(EstadoEncuestaCsat.PENDIENTE, encuestaOpt.get().getEstado());
                assertNotNull(encuestaOpt.get().getFechaEnvio());
                assertTrue(encuestaOpt.get().isActiva());

                System.out.println("  [OK] Ticket cerrado: Estado=" + ticketCerrado.getEstado()
                        + " | FechaCierre=" + ticketCerrado.getFechaCierre());
                System.out.println("  [BD] Encuesta CSAT creada automaticamente: ID="
                        + encuestaOpt.get().getId()
                        + " | Estado=" + encuestaOpt.get().getEstado()
                        + " | Activa=" + encuestaOpt.get().isActiva());
                System.out.println("  [BD] Auditoria completa en historial: "
                        + historialFinal.stream().map(TicketHistorial::getTipoEvento).toList());

                Allure.addAttachment(
                        "Resultado de cierre y encuesta CSAT",
                        "text/plain",
                        "Solicitud: POST /tickets/" + idTicket + "/cerrar\n"
                                + "HTTP: " + cierreResult.getResponse().getStatus() + "\n"
                                + "Estado final: " + ticketCerrado.getEstado() + "\n"
                                + "Fecha de resolución: " + ticketCerrado.getFechaResolucion() + "\n"
                                + "Fecha de cierre: " + ticketCerrado.getFechaCierre() + "\n"
                                + "Evento CIERRE registrado: "
                                + historialFinal.stream()
                                        .anyMatch(h -> "CIERRE".equals(h.getTipoEvento())) + "\n"
                                + "Encuesta CSAT generada: " + encuestaOpt.isPresent() + "\n"
                                + "Estado de encuesta: " + encuestaOpt.get().getEstado() + "\n"
                                + "Encuesta activa: " + encuestaOpt.get().isActiva());
            });

        } finally {
            // 6. Limpiar los registros creados para que la prueba no deje datos residuales.
            if (ticketId != null) {
                final Long idAEliminar = ticketId;

                Allure.step("6. Limpiar datos generados durante la prueba", () -> {
                    transactionTemplate.executeWithoutResult(status -> {
                        encuestaCsatRepository.findByTicketId(idAEliminar)
                                .ifPresent(encuestaCsatRepository::delete);
                        ticketRepository.findById(idAEliminar)
                                .ifPresent(ticketRepository::delete);
                    });

                    System.out.println("\n[CLEANUP] Ticket ID=" + idAEliminar
                            + " y su encuesta CSAT eliminados de H2.");

                    Allure.addAttachment(
                            "Limpieza de datos",
                            "text/plain",
                            "Ticket ID eliminado: " + idAEliminar + "\n"
                                    + "Encuesta CSAT asociada: eliminada si existía\n"
                                    + "Base de datos: H2");
                });
            }

            System.out.println("======================================================================\n");
        }
    }

    @Test
    @DisplayName("Debe rechazar creación de ticket cuando faltan campos obligatorios")
    @Feature("Validación de datos")
    @Story("Campos obligatorios del ticket")
    @Severity(SeverityLevel.NORMAL)
    @Description("Comprueba que el sistema rechace el registro de un ticket cuando no se "
            + "proporcionan cliente, asunto y descripción. También verifica que se presenten "
            + "los errores de validación y que no se inserte un registro inválido en H2.")
    @WithUserDetails(
            value = "admin@serviclient.com",
            userDetailsServiceBeanName = "customUserDetailsService")
    void debeRechazarCreacionDeTicketConDatosInvalidos() throws Exception {
        System.out.println("\n======================================================================");
        System.out.println(" PRUEBA DE INTEGRACION 2: VALIDACION DE FORMULARIO (@Valid)");
        System.out.println("======================================================================");

        long totalAntes = ticketRepository.count();

        Allure.step("1. Consultar cantidad inicial de tickets", () -> {
            System.out.println("[BD] Tickets existentes antes de la peticion: " + totalAntes);

            Allure.addAttachment(
                    "Cantidad inicial de tickets",
                    "text/plain",
                    "Registros de tickets antes de la solicitud: " + totalAntes);
        });

        Allure.step("2. Enviar solicitud con campos obligatorios incompletos", () -> {
            System.out.println("[ENVIO] POST /tickets sin clienteId, asunto ni descripcion...");

            MvcResult result = mockMvc.perform(post("/tickets")
                            .with(csrf())
                            .param("asunto", "")
                            .param("descripcion", ""))
                    .andExpect(status().isOk())
                    .andExpect(view().name("helpdesk/form"))
                    .andExpect(model().attributeHasFieldErrors(
                            "ticketDto", "clienteId", "asunto", "descripcion"))
                    .andReturn();

            imprimirHandler(result);

            long totalDespues = ticketRepository.count();

            assertEquals(totalAntes, totalDespues,
                    "No debe insertarse ningún ticket cuando fallan las validaciones");

            System.out.println("  [OK] HTTP " + result.getResponse().getStatus()
                    + " | Vista devuelta: " + result.getModelAndView().getViewName()
                    + " (con errores en clienteId, asunto, descripcion)");
            System.out.println("  [BD] Tickets existentes despues: " + totalDespues
                    + " (sin inserciones sucias)");

            Allure.addAttachment(
                    "Resultado de validación de campos obligatorios",
                    "text/plain",
                    "Solicitud: POST /tickets\n"
                            + "Cliente ID: no enviado\n"
                            + "Asunto: vacío\n"
                            + "Descripción: vacía\n"
                            + "HTTP obtenido: " + result.getResponse().getStatus() + "\n"
                            + "Vista devuelta: " + result.getModelAndView().getViewName() + "\n"
                            + "Errores de validación: clienteId, asunto y descripcion\n"
                            + "Tickets antes: " + totalAntes + "\n"
                            + "Tickets después: " + totalDespues + "\n"
                            + "Se insertó un registro inválido: NO");
        });

        System.out.println("======================================================================\n");
    }

    @Test
    @DisplayName("Debe denegar acceso a /tickets para un usuario con rol SUPERVISOR")
    @Feature("Seguridad y autorización")
    @Story("Control de acceso por roles")
    @Severity(SeverityLevel.NORMAL)
    @Description("Verifica que un usuario autenticado con el rol SUPERVISOR no pueda "
            + "acceder al listado de tickets, protegido para los roles autorizados, "
            + "y que Spring Security responda con HTTP 403 Forbidden.")
    @WithMockUser(username = "supervisor@serviclient.com", roles = "SUPERVISOR")
    void debeDenegarAccesoATicketsParaRolSupervisor() throws Exception {
        System.out.println("\n======================================================================");
        System.out.println(" PRUEBA DE INTEGRACION 3: SEGURIDAD POR ROLES (SPRING SECURITY)");
        System.out.println("======================================================================");

        Allure.step("1. Solicitar el listado de tickets con rol SUPERVISOR", () -> {
            System.out.println("[ENVIO] GET /tickets autenticado como rol SUPERVISOR "
                    + "(ruta restringida a ADMIN/AGENTE)...");

            MvcResult result = mockMvc.perform(get("/tickets"))
                    .andExpect(status().isForbidden())
                    .andReturn();

            System.out.println("  [OK] Acceso bloqueado por SecurityConfig -> HTTP "
                    + result.getResponse().getStatus() + " (Forbidden)");

            Allure.addAttachment(
                    "Resultado de autorización por roles",
                    "text/plain",
                    "Usuario de prueba: supervisor@serviclient.com\n"
                            + "Rol autenticado: SUPERVISOR\n"
                            + "Solicitud: GET /tickets\n"
                            + "Resultado esperado: HTTP 403 Forbidden\n"
                            + "Resultado obtenido: HTTP " + result.getResponse().getStatus() + "\n"
                            + "Acceso al módulo concedido: NO");
        });

        System.out.println("======================================================================\n");
    }

    private void imprimirHandler(MvcResult resultado) {
        if (resultado.getHandler() instanceof HandlerMethod handler) {
            System.out.println("  [MVC] Controlador: " + handler.getBeanType().getSimpleName()
                    + "." + handler.getMethod().getName() + "()");
        }
    }
}
