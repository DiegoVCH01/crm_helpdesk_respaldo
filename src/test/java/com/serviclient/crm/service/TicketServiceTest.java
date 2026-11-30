package com.serviclient.crm.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.serviclient.crm.dto.TicketDto;
import com.serviclient.crm.entity.*;
import com.serviclient.crm.entity.enums.*;
import com.serviclient.crm.repository.*;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@Epic("ServiClient CRM Helpdesk")
@Feature("Gestión de tickets")
@DisplayName("Pruebas unitarias - TicketService")
@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

  @Mock private TicketRepository ticketRepository;
  @Mock private TicketMensajeRepository ticketMensajeRepository;
  @Mock private TicketHistorialRepository ticketHistorialRepository;
  @Mock private EncuestaSatisfaccionRepository encuestaSatisfaccionRepository;
  @Mock private EncuestaCsatRepository encuestaCsatRepository;
  @Mock private RespuestaCsatRepository respuestaCsatRepository;
  @Mock private ClienteRepository clienteRepository;
  @Mock private ContactoRepository contactoRepository;
  @Mock private UsuarioRepository usuarioRepository;
  @Mock private CategoriaTicketRepository categoriaTicketRepository;
  @Mock private ConfiguracionSlaRepository configuracionSlaRepository;
  @Mock private EmpresaService empresaService;
  @Mock private HealthScoreService healthScoreService;
  @Mock private NotificacionService notificacionService;

  @InjectMocks private TicketService ticketService;

  private Empresa empresa;
  private RolEntity rolAgente;
  private Usuario agente;
  private Cliente cliente;
  private Ticket ticket;
  private CategoriaTicketEntity catSoftware;

  @BeforeEach
  void setUp() {
    empresa = Empresa.builder().id(1L).nombreComercial("ServiClient").build();

    rolAgente = RolEntity.builder().id(2L).nombre("Agente de Soporte").build();

    agente =
        Usuario.builder()
            .id(2L)
            .empresa(empresa)
            .rolEntity(rolAgente)
            .nombre("Carlos")
            .apellido("Ruiz")
            .email("carlos@serviclient.com")
            .build();

    cliente = Cliente.builder().id(10L).empresa(empresa).nombreComercial("NovaTech").build();

    catSoftware =
        CategoriaTicketEntity.builder().id(1L).empresa(empresa).nombre("Soporte Técnico").build();

    ticket =
        Ticket.builder()
            .id(100L)
            .numeroTicket("TK-4029")
            .empresa(empresa)
            .cliente(cliente)
            .categoriaEntity(catSoftware)
            .asunto("Problema de acceso")
            .descripcion("No puede iniciar sesión")
            .prioridad(PrioridadTicket.ALTA)
            .estado(EstadoTicket.ABIERTO)
            .createdAt(LocalDateTime.now())
            .slaRespuestaLimite(LocalDateTime.now().plusHours(4))
            .slaResolucionLimite(LocalDateTime.now().plusHours(48))
            .build();
  }

  @Test
  @Story("Creación de tickets y cálculo de SLA")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe crear un ticket calculando plazos de SLA y guardando el mensaje inicial")
  @Description("Comprueba la creación de un ticket con cliente, agente, categoría y prioridad. Verifica su código, estado inicial, fechas límite de SLA y los registros asociados.")
  void testCrearTicket() {
    TicketDto dto = new TicketDto();
    dto.setClienteId(10L);
    dto.setAgenteId(2L);
    dto.setAsunto("Falla en pasarela");
    dto.setDescripcion("Error 500 al pagar");
    dto.setCategoria(CategoriaTicket.FACTURACION);
    dto.setPrioridad(PrioridadTicket.CRITICA);
    dto.setCanalOrigen(CanalOrigen.PORTAL_WEB);

    Allure.step("1. Preparar los datos y simular las dependencias", () -> {
      when(empresaService.obtenerPorId(1L)).thenReturn(empresa);
      when(clienteRepository.findById(10L)).thenReturn(Optional.of(cliente));
      when(usuarioRepository.findById(2L)).thenReturn(Optional.of(agente));
      when(categoriaTicketRepository.findByEmpresaIdAndNombre(eq(1L), anyString()))
          .thenReturn(Optional.of(catSoftware));
      when(configuracionSlaRepository.findByEmpresaIdAndPrioridad(
              eq(1L), eq(PrioridadTicket.CRITICA)))
          .thenReturn(Optional.empty());
      when(ticketRepository.save(any(Ticket.class)))
          .thenAnswer(inv -> {
            Ticket t = inv.getArgument(0);
            t.setId(101L);
            return t;
          });
    });

    adjuntar(
        "Datos de entrada",
        "text/plain",
        "Empresa ID: 1\nCliente ID: 10\nAgente ID: 2\nAsunto: " + dto.getAsunto()
            + "\nPrioridad: " + dto.getPrioridad() + "\nCanal: " + dto.getCanalOrigen());

    Ticket creado =
        Allure.step("2. Ejecutar la creación del ticket", () -> {
          return ticketService.crearTicket(1L, dto, agente);
        });

    Allure.step("3. Verificar los datos principales y el SLA", () -> {
      assertNotNull(creado);
      assertNotNull(creado.getCodigo());
      assertTrue(creado.getCodigo().startsWith("TK-"));
      assertEquals(EstadoTicket.ABIERTO, creado.getEstado());
      assertNotNull(creado.getFechaLimitePrimeraRespuesta());
      assertNotNull(creado.getFechaLimiteResolucion());
    });

    Allure.step("4. Verificar los registros relacionados y las notificaciones", () -> {
      verify(ticketMensajeRepository, times(1)).save(any(TicketMensaje.class));
      verify(ticketHistorialRepository, times(1)).save(any(TicketHistorial.class));
      verify(healthScoreService, times(1)).recalcularYActualizarHealthScore(cliente);
      verify(notificacionService, times(1)).notificarAsignacionTicket(creado, agente);
    });

    adjuntar(
        "Resultado de creación del ticket",
        "text/plain",
        "Ticket creado: " + (creado != null)
            + "\nCódigo: " + creado.getCodigo()
            + "\nEstado esperado: ABIERTO"
            + "\nEstado obtenido: " + creado.getEstado()
            + "\nSLA primera respuesta: " + creado.getFechaLimitePrimeraRespuesta()
            + "\nSLA resolución: " + creado.getFechaLimiteResolucion()
            + "\nMensaje inicial guardado: verificación Mockito"
            + "\nHistorial guardado: verificación Mockito"
            + "\nHealth Score recalculado: verificación Mockito"
            + "\nNotificación de asignación: verificación Mockito");
  }

  @Test
  @Story("Conversación y primera respuesta")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe agregar mensaje de conversación y registrar primera respuesta si es agente")
  @Description("Verifica que una respuesta pública enviada por un agente se guarde y registre el cumplimiento de la primera respuesta del ticket.")
  void testAgregarMensajeRespuesta() {
    Allure.step("1. Preparar el ticket existente y el repositorio de mensajes", () -> {
      when(ticketRepository.findById(100L)).thenReturn(Optional.of(ticket));
      when(ticketMensajeRepository.save(any(TicketMensaje.class)))
          .thenAnswer(i -> i.getArgument(0));
    });

    Allure.step("2. Enviar una respuesta pública como agente", () ->
        ticketService.enviarMensaje(100L, agente, "Estamos revisando su caso.", false));

    Allure.step("3. Comprobar el registro de primera respuesta", () -> {
      assertTrue(ticket.isPrimeraRespuestaCumplida());
      assertNotNull(ticket.getFechaPrimeraRespuesta());
    });

    Allure.step("4. Verificar la persistencia del mensaje y el historial", () -> {
      verify(ticketMensajeRepository, times(1)).save(any(TicketMensaje.class));
      verify(ticketHistorialRepository, times(1)).save(any(TicketHistorial.class));
    });

    adjuntar(
        "Resultado de primera respuesta",
        "text/plain",
        "Ticket ID: 100\nTipo de mensaje: respuesta pública de agente"
            + "\nPrimera respuesta cumplida: " + ticket.isPrimeraRespuestaCumplida()
            + "\nFecha de primera respuesta: " + ticket.getFechaPrimeraRespuesta()
            + "\nMensaje guardado: sí\nEvento de historial guardado: sí");
  }

  @Test
  @Story("Notas internas de soporte")
  @Severity(SeverityLevel.NORMAL)
  @DisplayName("Debe agregar nota interna sin alterar los tiempos de primera respuesta al cliente")
  @Description("Comprueba que una nota interna se registre como mensaje privado y no marque la primera respuesta pública ni genere un evento de respuesta al cliente.")
  void testAgregarNotaInterna() {
    Allure.step("1. Preparar el ticket y simular la persistencia del mensaje", () -> {
      when(ticketRepository.findById(100L)).thenReturn(Optional.of(ticket));
      when(ticketMensajeRepository.save(any(TicketMensaje.class)))
          .thenAnswer(i -> i.getArgument(0));
    });

    Allure.step("2. Registrar una nota interna", () ->
        ticketService.enviarMensaje(
            100L, agente, "Nota confidencial del equipo técnico.", true));

    Allure.step("3. Verificar que no se altere la primera respuesta", () -> {
      assertFalse(ticket.isPrimeraRespuestaCumplida());
      assertNull(ticket.getFechaPrimeraRespuesta());
    });

    Allure.step("4. Verificar el mensaje y la ausencia de historial de respuesta pública", () -> {
      verify(ticketMensajeRepository, times(1)).save(any(TicketMensaje.class));
      verify(ticketHistorialRepository, never()).save(any(TicketHistorial.class));
    });

    adjuntar(
        "Resultado de nota interna",
        "text/plain",
        "Ticket ID: 100\nTipo: nota interna"
            + "\nPrimera respuesta cumplida: " + ticket.isPrimeraRespuestaCumplida()
            + "\nFecha de primera respuesta: " + ticket.getFechaPrimeraRespuesta()
            + "\nMensaje interno guardado: sí"
            + "\nEvento de historial de respuesta pública: no");
  }

  @Test
  @Story("Cierre de tickets y generación de CSAT")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe cerrar el ticket y generar encuesta de satisfacción cuando enviarCsat es true")
  @Description("Valida el cierre del ticket, el registro de las fechas de resolución y cierre, la generación de una encuesta CSAT y la actualización del Health Score.")
  void testCerrarTicketConCsat() {
    Allure.step("1. Preparar el ticket y las respuestas simuladas", () -> {
      when(ticketRepository.findById(100L)).thenReturn(Optional.of(ticket));
      when(ticketRepository.save(any(Ticket.class))).thenReturn(ticket);
      when(encuestaCsatRepository.save(any(EncuestaCsat.class)))
          .thenAnswer(i -> i.getArgument(0));
    });

    Allure.step("2. Cerrar el ticket solicitando la encuesta CSAT", () ->
        ticketService.cerrarTicket(100L, true, "Caso solucionado", agente));

    Allure.step("3. Comprobar el estado y las fechas de cierre", () -> {
      assertEquals(EstadoTicket.CERRADO, ticket.getEstado());
      assertNotNull(ticket.getFechaResolucion());
      assertNotNull(ticket.getFechaCierre());
    });

    Allure.step("4. Verificar la encuesta, el historial y el Health Score", () -> {
      verify(encuestaCsatRepository, times(1)).save(any(EncuestaCsat.class));
      verify(ticketHistorialRepository, times(1)).save(any(TicketHistorial.class));
      verify(healthScoreService, times(1)).recalcularYActualizarHealthScore(cliente);
    });

    adjuntar(
        "Resultado del cierre y CSAT",
        "text/plain",
        "Ticket ID: 100\nEstado esperado: CERRADO\nEstado obtenido: " + ticket.getEstado()
            + "\nFecha de resolución: " + ticket.getFechaResolucion()
            + "\nFecha de cierre: " + ticket.getFechaCierre()
            + "\nGuardado de encuesta CSAT: verificación Mockito"
            + "\nRegistro de historial: verificación Mockito"
            + "\nRecalculo de Health Score: verificación Mockito");
  }

  @Test
  @Story("Asignación de agentes")
  @Severity(SeverityLevel.NORMAL)
  @DisplayName("Debe asignar agente a un ticket y registrar en auditoría")
  @Description("Comprueba que el servicio asigne el agente indicado al ticket y registre el cambio en el historial, además de emitir la notificación correspondiente.")
  void testAsignarAgente() {
    Allure.step("1. Preparar el ticket y localizar al agente", () -> {
      when(ticketRepository.findById(100L)).thenReturn(Optional.of(ticket));
      when(usuarioRepository.findById(2L)).thenReturn(Optional.of(agente));
      when(ticketRepository.save(any(Ticket.class))).thenReturn(ticket);
    });

    Allure.step("2. Ejecutar la asignación del agente", () ->
        ticketService.asignarAgente(100L, 2L, agente));

    Allure.step("3. Verificar la asignación y sus efectos", () -> {
      assertEquals(agente, ticket.getAgente());
      verify(ticketHistorialRepository, times(1)).save(any(TicketHistorial.class));
      verify(notificacionService, times(1)).notificarAsignacionTicket(ticket, agente);
    });

    adjuntar(
        "Resultado de asignación",
        "text/plain",
        "Ticket ID: 100\nAgente esperado: " + agente.getEmail()
            + "\nAgente asignado: " + ticket.getAgente().getEmail()
            + "\nHistorial de auditoría: guardado"
            + "\nNotificación de asignación: verificada");
  }

  private void adjuntar(String nombre, String tipo, String contenido) {
    Allure.addAttachment(nombre, tipo, contenido, ".txt");
  }

}
