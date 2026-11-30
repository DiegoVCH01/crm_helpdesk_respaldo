package com.serviclient.crm;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.serviclient.crm.entity.Cliente;
import com.serviclient.crm.entity.ClienteServicio;
import com.serviclient.crm.entity.Empresa;
import com.serviclient.crm.entity.Renovacion;
import com.serviclient.crm.entity.enums.EstadoCliente;
import com.serviclient.crm.entity.enums.EstadoRenovacion;
import com.serviclient.crm.entity.enums.EstadoServicioCliente;
import com.serviclient.crm.entity.enums.EstadoTicket;
import com.serviclient.crm.entity.enums.PrioridadTicket;
import com.serviclient.crm.repository.ClienteRepository;
import com.serviclient.crm.repository.ClienteServicioRepository;
import com.serviclient.crm.repository.EncuestaCsatRepository;
import com.serviclient.crm.repository.HealthScoreHistorialRepository;
import com.serviclient.crm.repository.RenovacionRepository;
import com.serviclient.crm.repository.TicketRepository;
import com.serviclient.crm.service.HealthScoreService;
import com.serviclient.crm.service.NotificacionService;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@Epic("ServiClient CRM Helpdesk")
@Feature("Health Score de clientes")
@DisplayName("Pruebas unitarias - HealthScoreService")
@ExtendWith(MockitoExtension.class)
class HealthScoreServiceTest {

  @Mock private TicketRepository ticketRepository;
  @Mock private ClienteRepository clienteRepository;
  @Mock private EncuestaCsatRepository encuestaCsatRepository;
  @Mock private HealthScoreHistorialRepository healthScoreHistorialRepository;

  @InjectMocks private HealthScoreService healthScoreService;

  @Mock private NotificacionService notificacionService;
  @Mock private RenovacionRepository renovacionRepository;
  @Mock private ClienteServicioRepository clienteServicioRepository;

  private Empresa empresa;
  private Cliente cliente;

  @BeforeEach
  void setUp() {
    empresa =
        Empresa.builder()
            .id(1L)
            .nombreComercial("ServiClient")
            .factorTicketsCriticos(true)
            .factorCsat(true)
            .factorRenovacionProxima(true)
            .build();

    cliente =
        Cliente.builder().id(10L).empresa(empresa).nombreComercial("NovaTech Solutions").build();
    cliente.setFechaInicio(LocalDate.now().minusMonths(6));
    cliente.setFechaRenovacion(LocalDate.now().plusDays(15));
    cliente.setHealthScore(80);
  }

  @Test
  @Story("Cálculo de puntaje y clasificación de riesgo")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe reducir el Health Score y clasificar al cliente en riesgo")
  @Description("Comprueba la penalización del puntaje por tickets abiertos, tickets críticos y una calificación CSAT baja. El resultado esperado es 35 puntos y estado EN_RIESGO.")
  void testRecalcularHealthScoreEnRiesgo() {
    Allure.step("1. Preparar los indicadores de riesgo del cliente", () -> {
      when(ticketRepository.countByClienteIdAndEstadoNot(eq(10L), eq(EstadoTicket.CERRADO)))
          .thenReturn(3L);
      when(ticketRepository.countByClienteIdAndPrioridadAndEstadoNot(
              eq(10L), eq(PrioridadTicket.CRITICA), eq(EstadoTicket.CERRADO)))
          .thenReturn(2L);
      when(encuestaCsatRepository.findAverageScoreByClienteId(10L)).thenReturn(2.5);
    });

    adjuntar(
        "Indicadores simulados",
        "text/plain",
        "Cliente ID: 10\nTickets abiertos: 3\nTickets críticos abiertos: 2"
            + "\nPromedio CSAT: 2.5\nPuntaje base considerado: 100");

    int score = Allure.step("2. Ejecutar el recálculo del Health Score", () -> {
      return healthScoreService.recalcularYActualizarHealthScore(cliente);
    });

    Allure.step("3. Validar el puntaje y la clasificación obtenidos", () -> {
      assertEquals(35, score);
      assertEquals(EstadoCliente.EN_RIESGO, cliente.getEstadoSalud());
    });

    adjuntar(
        "Resultado del Health Score",
        "text/plain",
        "Cálculo esperado: 100 - 15 (tickets abiertos) - 30 (tickets críticos)"
            + " - 20 (CSAT bajo) = 35"
            + "\nPuntaje obtenido: " + score
            + "\nEstado esperado: EN_RIESGO"
            + "\nEstado obtenido: " + cliente.getEstadoSalud());
  }

  @Test
  @Story("Identificación de factores de riesgo")
  @Severity(SeverityLevel.NORMAL)
  @DisplayName("Debe identificar los factores de riesgo de un cliente")
  @Description("Verifica que el servicio devuelva factores de riesgo cuando el cliente presenta tickets críticos abiertos.")
  void testFactoresDeRiesgoDetectados() {
    Allure.step("1. Simular un ticket crítico abierto", () -> {
      when(ticketRepository.countByClienteIdAndPrioridadAndEstadoNot(
              eq(10L), eq(PrioridadTicket.CRITICA), eq(EstadoTicket.CERRADO)))
          .thenReturn(1L);
    });

    List<HealthScoreService.FactorSalud> factores =
        Allure.step("2. Consultar los factores de riesgo", () -> {
          return healthScoreService.obtenerFactoresRiesgo(cliente);
        });

    Allure.step("3. Verificar que se identifique el factor de tickets críticos", () -> {
      assertFalse(factores.isEmpty());
      assertTrue(factores.stream().anyMatch(
          f -> f.getTitulo().equals("Tickets Críticos Abiertos")));
    });

    adjuntar(
        "Factores de riesgo encontrados",
        "text/plain",
        "Cliente ID: 10\nCantidad de factores: " + factores.size()
            + "\nFactores: " + factores.stream().map(HealthScoreService.FactorSalud::getTitulo).toList());
  }

  @Test
  @Story("Comportamiento sin respuestas CSAT")
  @Severity(SeverityLevel.NORMAL)
  @DisplayName("No debe penalizar el Health Score cuando no existen encuestas respondidas")
  @Description("Comprueba que la ausencia de respuestas CSAT no genere una penalización y que el cliente conserve el puntaje base cuando no hay otros indicadores negativos.")
  void testHealthScoreSinEncuestasNoPenaliza() {
    Allure.step("1. Simular que no existen respuestas CSAT", () -> {
      when(encuestaCsatRepository.findAverageScoreByClienteId(10L)).thenReturn(0.0);
    });

    int score = Allure.step("2. Recalcular el Health Score", () -> {
      return healthScoreService.recalcularYActualizarHealthScore(cliente);
    });

    Allure.step("3. Comprobar que no se aplique penalización", () ->
        assertEquals(100, score));

    adjuntar(
        "Resultado sin encuestas",
        "text/plain",
        "Promedio CSAT devuelto por el repositorio: 0.0"
            + "\nPuntaje esperado: 100\nPuntaje obtenido: " + score
            + "\nPenalización por CSAT: no aplicada");
  }

  @Test
  @Story("Penalización por renovaciones vencidas")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe penalizar el Health Score cuando existe una renovación vencida")
  @Description("Verifica que una renovación pendiente cuya fecha de vencimiento ya pasó reduzca el puntaje del cliente.")
  void testRenovacionVencidaPenalizaHealthScore() {
    Renovacion renovacion =
        Renovacion.builder()
            .estado(EstadoRenovacion.PENDIENTE)
            .fechaVencimiento(LocalDate.now().minusDays(5))
            .build();

    Allure.step("1. Preparar una renovación pendiente vencida", () -> {
      when(renovacionRepository.findByClienteId(10L)).thenReturn(List.of(renovacion));
    });

    int score = Allure.step("2. Recalcular el Health Score", () -> {
      return healthScoreService.recalcularYActualizarHealthScore(cliente);
    });

    Allure.step("3. Verificar la penalización esperada", () ->
        assertEquals(60, score));

    adjuntar(
        "Resultado de renovación vencida",
        "text/plain",
        "Estado de renovación: " + renovacion.getEstado()
            + "\nFecha de vencimiento: " + renovacion.getFechaVencimiento()
            + "\nPuntaje esperado: 60\nPuntaje obtenido: " + score);
  }

  @Test
  @Story("Renovaciones completadas")
  @Severity(SeverityLevel.NORMAL)
  @DisplayName("No debe penalizar una renovación completada")
  @Description("Comprueba que una renovación con estado RENOVADO no reduzca el Health Score por vencimiento.")
  void testRenovacionCompletadaNoPenaliza() {
    Renovacion renovacion =
        Renovacion.builder()
            .estado(EstadoRenovacion.RENOVADO)
            .fechaVencimiento(LocalDate.now().minusDays(5))
            .build();

    Allure.step("1. Preparar una renovación completada", () -> {
      when(renovacionRepository.findByClienteId(10L)).thenReturn(List.of(renovacion));
    });

    int score = Allure.step("2. Recalcular el Health Score", () -> {
      return healthScoreService.recalcularYActualizarHealthScore(cliente);
    });

    Allure.step("3. Verificar que no exista penalización", () ->
        assertEquals(100, score));

    adjuntar(
        "Resultado de renovación completada",
        "text/plain",
        "Estado de renovación: " + renovacion.getEstado()
            + "\nFecha de vencimiento registrada: " + renovacion.getFechaVencimiento()
            + "\nPuntaje esperado: 100\nPuntaje obtenido: " + score);
  }

  @Test
  @Story("Rechazo definitivo de renovación")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe penalizar el Health Score ante un rechazo definitivo de renovación")
  @Description("Verifica que una renovación con estado NO_RENOVADO genere la penalización correspondiente al calcular el Health Score.")
  void testRechazoDefinitivoPenalizaHealthScore() {
    Renovacion renovacion =
        Renovacion.builder()
            .estado(EstadoRenovacion.NO_RENOVADO)
            .fechaVencimiento(LocalDate.now().minusDays(5))
            .build();

    Allure.step("1. Preparar una renovación con rechazo definitivo", () -> {
      when(renovacionRepository.findByClienteId(10L)).thenReturn(List.of(renovacion));
    });

    int score = Allure.step("2. Recalcular el Health Score", () -> {
      return healthScoreService.recalcularYActualizarHealthScore(cliente);
    });

    Allure.step("3. Comprobar la penalización", () ->
        assertEquals(60, score));

    adjuntar(
        "Resultado de rechazo definitivo",
        "text/plain",
        "Estado de renovación: " + renovacion.getEstado()
            + "\nPuntaje esperado: 60\nPuntaje obtenido: " + score);
  }

  @Test
  @Story("Servicios vencidos")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe penalizar el Health Score cuando un servicio activo ya venció")
  @Description("Comprueba que un servicio marcado como activo, pero con fecha de fin anterior a la fecha actual, reduzca el puntaje del cliente.")
  void testServicioVencidoSinRenovacionPenaliza() {
    ClienteServicio servicio =
        ClienteServicio.builder()
            .estado(EstadoServicioCliente.ACTIVO)
            .fechaFin(LocalDate.now().minusDays(2))
            .build();

    Allure.step("1. Preparar un servicio activo con fecha de fin vencida", () -> {
      when(clienteServicioRepository.findByClienteId(10L)).thenReturn(List.of(servicio));
    });

    int score = Allure.step("2. Recalcular el Health Score", () -> {
      return healthScoreService.recalcularYActualizarHealthScore(cliente);
    });

    Allure.step("3. Verificar la penalización aplicada", () ->
        assertEquals(60, score));

    adjuntar(
        "Resultado de servicio vencido",
        "text/plain",
        "Estado del servicio: " + servicio.getEstado()
            + "\nFecha de fin: " + servicio.getFechaFin()
            + "\nPuntaje esperado: 60\nPuntaje obtenido: " + score);
  }

  private void adjuntar(String nombre, String tipo, String contenido) {
    Allure.addAttachment(nombre, tipo, contenido, ".txt");
  }

}
