package com.serviclient.crm;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.serviclient.crm.entity.*;
import com.serviclient.crm.entity.enums.*;
import com.serviclient.crm.repository.*;
import com.serviclient.crm.service.*;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@Epic("ServiClient CRM Helpdesk")
@Feature("Negociación de renovaciones")
@DisplayName("Pruebas unitarias - NegociacionRenovacionService")
@ExtendWith(MockitoExtension.class)
class NegociacionRenovacionServiceTest {

  @Mock private RenovacionRepository renovacionRepository;
  @Mock private RenovacionSeguimientoRepository seguimientoRepository;
  @Mock private ClienteServicioRepository clienteServicioRepository;
  @Mock private HealthScoreService healthScoreService;
  @Mock private NotificacionService notificacionService;

  @InjectMocks private NegociacionRenovacionService service;

  private Empresa empresa;
  private Cliente cliente;
  private ClienteServicio contrato;
  private Renovacion renovacion;
  private CuentaPortal cuenta;

  @BeforeEach
  void setUp() {
    empresa = Empresa.builder().id(1L).nombreComercial("ServiClient").build();

    cliente =
        Cliente.builder().id(20L).empresa(empresa).nombreComercial("Banco Metropolitano").build();

    contrato =
        ClienteServicio.builder()
            .id(30L)
            .cliente(cliente)
            .fechaFin(LocalDate.now().minusDays(5))
            .estado(EstadoServicioCliente.ACTIVO)
            .build();

    renovacion =
        Renovacion.builder()
            .id(40L)
            .empresa(empresa)
            .cliente(cliente)
            .clienteServicio(contrato)
            .fechaVencimiento(LocalDate.now().minusDays(5))
            .fechaPropuesta(LocalDate.now().plusYears(1))
            .pendienteDe("CLIENTE")
            .estado(EstadoRenovacion.EN_NEGOCIACION)
            .build();

    Contacto contacto =
        Contacto.builder().id(50L).cliente(cliente).esContactoPrincipal(true).build();

    cuenta = CuentaPortal.builder().id(60L).contacto(contacto).estado("ACTIVO").build();
  }

  @Test
  @Story("Autorización de clientes en renovaciones")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe impedir que otro cliente acepte una propuesta de renovación")
  @Description("Comprueba que una cuenta del portal perteneciente a otro cliente no pueda responder una propuesta que no le corresponde y que no se persistan cambios.")
  void otroClienteNoPuedeAceptarPropuesta() {
    Allure.step("1. Preparar la renovación y la cuenta de un cliente diferente", () -> {
      when(renovacionRepository.findById(40L)).thenReturn(Optional.of(renovacion));
      Cliente otroCliente = Cliente.builder().id(999L).build();
      cuenta.getContacto().setCliente(otroCliente);
    });

    IllegalArgumentException error =
        Allure.step("2. Intentar aceptar la propuesta con la cuenta no autorizada", () -> {
          return assertThrows(
                IllegalArgumentException.class,
                () -> service.responderCliente(40L, cuenta, "ACEPTAR", null, ""));
        });

    Allure.step("3. Verificar que no se hayan guardado cambios", () -> {
      verify(renovacionRepository, never()).save(any());
      verifyNoInteractions(clienteServicioRepository);
    });

    adjuntar(
        "Resultado de autorización",
        "text/plain",
        "Renovación ID: 40\nCliente propietario: 20\nCliente de la cuenta: 999"
            + "\nResultado: operación rechazada"
            + "\nExcepción: " + error.getClass().getSimpleName()
            + "\nPersistencia de renovación: no realizada"
            + "\nModificación del contrato: no realizada");
  }

  @Test
  @Story("Autorización de contactos del portal")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe impedir que un contacto secundario acepte una propuesta")
  @Description("Verifica que únicamente el contacto principal pueda responder la propuesta de renovación y que un contacto secundario no provoque cambios.")
  void contactoSecundarioNoPuedeAceptarPropuesta() {
    Allure.step("1. Preparar la renovación y marcar la cuenta como contacto secundario", () -> {
      when(renovacionRepository.findById(40L)).thenReturn(Optional.of(renovacion));
      cuenta.getContacto().setEsPrincipal(false);
    });

    IllegalArgumentException error =
        Allure.step("2. Intentar aceptar la propuesta como contacto secundario", () -> {
          return assertThrows(
                IllegalArgumentException.class,
                () -> service.responderCliente(40L, cuenta, "ACEPTAR", null, ""));
        });

    Allure.step("3. Verificar que la operación no modifique la información", () -> {
      verify(renovacionRepository, never()).save(any());
      verifyNoInteractions(clienteServicioRepository);
    });

    adjuntar(
        "Resultado de validación del contacto",
        "text/plain",
        "Renovación ID: 40\nContacto principal: false"
            + "\nResultado: operación rechazada"
            + "\nExcepción: " + error.getClass().getSimpleName()
            + "\nRenovación guardada: no\nContrato modificado: no");
  }

  @Test
  @Story("Registro de contraofertas")
  @Severity(SeverityLevel.NORMAL)
  @DisplayName("Debe registrar una contraoferta sin modificar el contrato vigente")
  @Description("Comprueba que una contraoferta actualice la fecha propuesta y el responsable de la siguiente respuesta, sin extender anticipadamente el contrato.")
  void contraofertaNoModificaContrato() {
    Allure.step("1. Preparar la renovación en negociación", () -> {
      when(renovacionRepository.findById(40L)).thenReturn(Optional.of(renovacion));
    });

    LocalDate fechaAnterior = contrato.getFechaFin();
    LocalDate nuevaFecha = LocalDate.now().plusMonths(9);

    Allure.step("2. Enviar una contraoferta desde el portal del cliente", () -> {
      service.responderCliente(
          40L, cuenta, "CONTRAOFERTA", nuevaFecha, "Solicitamos otra fecha.");
    });

    Allure.step("3. Verificar la propuesta y la integridad del contrato", () -> {
      assertEquals("ADMIN", renovacion.getPendienteDe());
      assertEquals(nuevaFecha, renovacion.getFechaPropuesta());
      assertEquals(fechaAnterior, contrato.getFechaFin());
      verifyNoInteractions(clienteServicioRepository);
    });

    adjuntar(
        "Resultado de contraoferta",
        "text/plain",
        "Fecha anterior del contrato: " + fechaAnterior
            + "\nNueva fecha propuesta: " + renovacion.getFechaPropuesta()
            + "\nPendiente de respuesta: " + renovacion.getPendienteDe()
            + "\nFecha de fin del contrato después de la contraoferta: " + contrato.getFechaFin()
            + "\nContrato extendido antes de aceptar: no");
  }

  @Test
  @Story("Aceptación de propuestas de renovación")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe renovar el contrato cuando el cliente acepta la propuesta")
  @Description("Valida que la aceptación cambie el estado de la renovación, actualice la fecha de fin del contrato y genere un nuevo ciclo de renovación pendiente.")
  void aceptarPropuestaRenuevaContrato() {
    Allure.step("1. Preparar la renovación y recuperar la fecha propuesta", () -> {
      when(renovacionRepository.findById(40L)).thenReturn(Optional.of(renovacion));
    });

    LocalDate fechaAceptada = renovacion.getFechaPropuesta();

    Allure.step("2. Registrar la aceptación del cliente", () -> {
      service.responderCliente(40L, cuenta, "ACEPTAR", null, "Aceptamos.");
    });

    Allure.step("3. Verificar el estado de la renovación y la actualización del contrato", () -> {
      assertEquals(EstadoRenovacion.RENOVADO, renovacion.getEstado());
      assertEquals(fechaAceptada, contrato.getFechaFin());
      assertNull(renovacion.getPendienteDe());
      verify(clienteServicioRepository).save(contrato);
    });

    ArgumentCaptor<Renovacion> captor = ArgumentCaptor.forClass(Renovacion.class);

    Allure.step("4. Verificar que se registre un nuevo ciclo de renovación", () -> {
      verify(renovacionRepository, times(2)).save(captor.capture());
      Renovacion nuevoCiclo = captor.getAllValues().get(1);
      assertEquals(EstadoRenovacion.PENDIENTE, nuevoCiclo.getEstado());
      assertEquals(fechaAceptada, nuevoCiclo.getFechaVencimiento());
    });

    Renovacion nuevoCiclo = captor.getAllValues().get(1);
    adjuntar(
        "Resultado de aceptación",
        "text/plain",
        "Estado de la renovación original: " + renovacion.getEstado()
            + "\nFecha aceptada: " + fechaAceptada
            + "\nNueva fecha fin del contrato: " + contrato.getFechaFin()
            + "\nResponsable pendiente: " + renovacion.getPendienteDe()
            + "\nEstado del nuevo ciclo: " + nuevoCiclo.getEstado()
            + "\nVencimiento del nuevo ciclo: " + nuevoCiclo.getFechaVencimiento());
  }

  @Test
  @Story("Control de respuestas duplicadas")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe impedir aceptar dos veces la misma propuesta")
  @Description("Comprueba que una propuesta ya aceptada no pueda procesarse nuevamente y que el contrato no se guarde más de una vez.")
  void noPermiteAceptarDosVeces() {
    Allure.step("1. Preparar una renovación disponible para aceptar", () -> {
      when(renovacionRepository.findById(40L)).thenReturn(Optional.of(renovacion));
    });

    Allure.step("2. Registrar la primera aceptación", () -> {
      service.responderCliente(40L, cuenta, "ACEPTAR", null, "");
    });

    IllegalArgumentException error =
        Allure.step("3. Intentar aceptar nuevamente la misma propuesta", () -> {
          return assertThrows(
                IllegalArgumentException.class,
                () -> service.responderCliente(40L, cuenta, "ACEPTAR", null, ""));
        });

    Allure.step("4. Verificar que el contrato solo se haya guardado una vez", () -> {
      verify(clienteServicioRepository, times(1)).save(contrato);
    });

    adjuntar(
        "Resultado de control de duplicidad",
        "text/plain",
        "Primera aceptación: procesada"
            + "\nSegunda aceptación: rechazada"
            + "\nExcepción: " + error.getClass().getSimpleName()
            + "\nGuardados del contrato: 1");
  }

  @Test
  @Story("Rechazo definitivo de renovaciones")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe registrar el rechazo definitivo sin extender el contrato")
  @Description("Verifica que el rechazo definitivo cambie el estado de la renovación a NO_RENOVADO y mantenga la fecha de fin original del contrato.")
  void rechazoDefinitivoNoExtiendeContrato() {
    Allure.step("1. Preparar la renovación en negociación", () -> {
      when(renovacionRepository.findById(40L)).thenReturn(Optional.of(renovacion));
    });

    LocalDate fechaAnterior = contrato.getFechaFin();

    Allure.step("2. Registrar el rechazo definitivo del cliente", () -> {
      service.responderCliente(
          40L, cuenta, "RECHAZAR_DEFINITIVO", null, "No deseamos renovar.");
    });

    Allure.step("3. Verificar el estado final y la fecha del contrato", () -> {
      assertEquals(EstadoRenovacion.NO_RENOVADO, renovacion.getEstado());
      assertNull(renovacion.getPendienteDe());
      assertEquals(fechaAnterior, contrato.getFechaFin());
      verifyNoInteractions(clienteServicioRepository);
    });

    adjuntar(
        "Resultado de rechazo definitivo",
        "text/plain",
        "Estado esperado: NO_RENOVADO"
            + "\nEstado obtenido: " + renovacion.getEstado()
            + "\nPendiente de respuesta: " + renovacion.getPendienteDe()
            + "\nFecha original del contrato: " + fechaAnterior
            + "\nFecha final del contrato: " + contrato.getFechaFin()
            + "\nContrato extendido: no");
  }

  private void adjuntar(String nombre, String tipo, String contenido) {
    Allure.addAttachment(nombre, tipo, contenido, ".txt");
  }

}
