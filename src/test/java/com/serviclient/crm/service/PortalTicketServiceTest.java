package com.serviclient.crm.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.serviclient.crm.entity.Cliente;
import com.serviclient.crm.entity.Contacto;
import com.serviclient.crm.entity.CuentaPortal;
import com.serviclient.crm.entity.EncuestaCsat;
import com.serviclient.crm.entity.RespuestaCsat;
import com.serviclient.crm.entity.enums.EstadoEncuestaCsat;
import com.serviclient.crm.repository.EncuestaCsatRepository;
import com.serviclient.crm.repository.RespuestaCsatRepository;
import com.serviclient.crm.repository.TicketAdjuntoRepository;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@Epic("ServiClient CRM Helpdesk")
@Feature("Portal del cliente y encuestas CSAT")
@DisplayName("Pruebas unitarias - PortalTicketService")
@ExtendWith(MockitoExtension.class)
class PortalTicketServiceTest {

  @Mock private TicketService ticketService;
  @Mock private TicketAdjuntoRepository ticketAdjuntoRepository;
  @Mock private EncuestaCsatRepository encuestaCsatRepository;
  @Mock private RespuestaCsatRepository respuestaCsatRepository;
  @Mock private HealthScoreService healthScoreService;
  @Mock private NotificacionService notificacionService;

  @InjectMocks private PortalTicketService portalTicketService;

  private Cliente cliente;
  private CuentaPortal cuenta;
  private EncuestaCsat encuesta;

  @BeforeEach
  void setUp() {
    cliente = Cliente.builder().id(10L).build();

    Contacto contacto = Contacto.builder().id(20L).cliente(cliente).build();

    cuenta = CuentaPortal.builder().contacto(contacto).build();

    encuesta =
        EncuestaCsat.builder()
            .id(30L)
            .cliente(cliente)
            .contacto(contacto)
            .estado(EstadoEncuestaCsat.PENDIENTE)
            .activa(true)
            .build();
  }

  @Test
  @Story("Registro de respuestas CSAT")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe guardar una encuesta CSAT válida")
  @Description("Comprueba que una calificación válida se registre con su comentario, actualice el estado de la encuesta y solicite el recálculo del Health Score.")
  void debeGuardarEncuestaValida() {
    Allure.step("1. Preparar una encuesta pendiente del cliente", () -> {
      when(encuestaCsatRepository.findById(30L)).thenReturn(Optional.of(encuesta));
    });

    Allure.step("2. Enviar una calificación válida con comentario", () -> {
      portalTicketService.responderEncuestaCsat(
          30L, 5, "Excelente atención", cuenta);
    });

    ArgumentCaptor<RespuestaCsat> captor =
        ArgumentCaptor.forClass(RespuestaCsat.class);

    Allure.step("3. Verificar los datos de la respuesta guardada", () -> {
      verify(respuestaCsatRepository).save(captor.capture());
      RespuestaCsat respuesta = captor.getValue();
      assertEquals(5, respuesta.getPuntuacion());
      assertEquals("Excelente atención", respuesta.getComentario());
      assertEquals(encuesta, respuesta.getEncuesta());
    });

    Allure.step("4. Verificar el estado de la encuesta y el recálculo del Health Score", () -> {
      assertEquals(EstadoEncuestaCsat.RESPONDIDA, encuesta.getEstado());
      assertNotNull(encuesta.getFechaRespuesta());
      verify(encuestaCsatRepository).save(encuesta);
      verify(healthScoreService).recalcularYActualizarHealthScore(cliente);
    });

    RespuestaCsat respuesta = captor.getValue();
    adjuntar(
        "Resultado de respuesta CSAT",
        "text/plain",
        "Encuesta ID: 30\nCliente ID: 10"
            + "\nPuntuación enviada: 5\nPuntuación guardada: " + respuesta.getPuntuacion()
            + "\nComentario: " + respuesta.getComentario()
            + "\nEstado final de encuesta: " + encuesta.getEstado()
            + "\nFecha de respuesta: " + encuesta.getFechaRespuesta()
            + "\nRecálculo de Health Score: verificado");
  }

  @ParameterizedTest(name = "Calificación inválida: {0}")
  @NullSource
  @ValueSource(ints = {0, -1, 6, 10})
  @Story("Validación del rango de calificaciones")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe rechazar calificaciones CSAT fuera del rango permitido")
  @Description("Verifica que el servicio rechace calificaciones nulas o fuera del rango válido de 1 a 5 y que no guarde respuestas ni recalcule el Health Score.")
  void debeRechazarCalificacionesInvalidas(Integer puntuacion) {
    Allure.step("1. Preparar la encuesta pendiente", () -> {
      when(encuestaCsatRepository.findById(30L)).thenReturn(Optional.of(encuesta));
    });

    IllegalArgumentException error =
        Allure.step("2. Intentar registrar la calificación inválida", () -> {
          return assertThrows(
                IllegalArgumentException.class,
                () -> portalTicketService.responderEncuestaCsat(
                    30L, puntuacion, "Prueba", cuenta));
        });

    Allure.step("3. Comprobar que no se persista una respuesta inválida", () -> {
      verifyNoInteractions(respuestaCsatRepository);
      verify(healthScoreService, never()).recalcularYActualizarHealthScore(any());
    });

    adjuntar(
        "Resultado de validación de puntuación",
        "text/plain",
        "Puntuación recibida: " + puntuacion
            + "\nRango permitido: 1 a 5"
            + "\nResultado: rechazada"
            + "\nExcepción: " + error.getClass().getSimpleName()
            + "\nRespuesta guardada: no"
            + "\nHealth Score recalculado: no");
  }

  @Test
  @Story("Autorización de encuestas por contacto")
  @Severity(SeverityLevel.CRITICAL)
  @DisplayName("Debe rechazar una encuesta perteneciente a otro contacto")
  @Description("Comprueba que una cuenta del portal no pueda responder una encuesta asociada a un contacto diferente, aunque pertenezca al mismo cliente.")
  void debeRechazarEncuestaDeOtroContacto() {
    Contacto otroContacto = Contacto.builder().id(99L).cliente(cliente).build();
    CuentaPortal otraCuenta = CuentaPortal.builder().contacto(otroContacto).build();

    Allure.step("1. Preparar la encuesta y una cuenta con otro contacto", () -> {
      when(encuestaCsatRepository.findById(30L)).thenReturn(Optional.of(encuesta));
    });

    ResponseStatusException error =
        Allure.step("2. Intentar responder la encuesta desde el otro contacto", () -> {
          return assertThrows(
                ResponseStatusException.class,
                () -> portalTicketService.responderEncuestaCsat(
                    30L, 5, "Prueba", otraCuenta));
        });

    Allure.step("3. Verificar que no se registre una respuesta", () ->
        verifyNoInteractions(respuestaCsatRepository));

    adjuntar(
        "Resultado de autorización de contacto",
        "text/plain",
        "Contacto asociado a la encuesta: 20"
            + "\nContacto de la cuenta: 99"
            + "\nResultado: acceso rechazado"
            + "\nEstado HTTP de la excepción: " + error.getStatusCode()
            + "\nRespuesta CSAT guardada: no");
  }

  @Test
  @Story("Control de encuestas respondidas")
  @Severity(SeverityLevel.NORMAL)
  @DisplayName("Debe rechazar una encuesta que ya fue respondida")
  @Description("Verifica que una encuesta con estado RESPONDIDA no admita un segundo registro de calificación.")
  void debeRechazarEncuestaYaRespondida() {
    encuesta.setEstado(EstadoEncuestaCsat.RESPONDIDA);

    Allure.step("1. Preparar una encuesta que ya fue respondida", () -> {
      when(encuestaCsatRepository.findById(30L)).thenReturn(Optional.of(encuesta));
    });

    IllegalArgumentException error =
        Allure.step("2. Intentar registrar una segunda respuesta", () -> {
          return assertThrows(
                IllegalArgumentException.class,
                () -> portalTicketService.responderEncuestaCsat(
                    30L, 5, "Prueba", cuenta));
        });

    Allure.step("3. Verificar que no se cree otra respuesta", () ->
        verifyNoInteractions(respuestaCsatRepository));

    adjuntar(
        "Resultado de control de encuesta duplicada",
        "text/plain",
        "Encuesta ID: 30\nEstado previo: RESPONDIDA"
            + "\nResultado: segunda respuesta rechazada"
            + "\nExcepción: " + error.getClass().getSimpleName()
            + "\nNueva respuesta guardada: no");
  }

  @Test
  @Story("Validación de comentarios CSAT")
  @Severity(SeverityLevel.NORMAL)
  @DisplayName("Debe rechazar un comentario que exceda la longitud permitida")
  @Description("Comprueba que el servicio rechace comentarios de más de 2000 caracteres y no persista una respuesta CSAT inválida.")
  void debeRechazarComentarioDemasiadoLargo() {
    String comentario = "A".repeat(2001);

    Allure.step("1. Preparar la encuesta y un comentario de 2001 caracteres", () -> {
      when(encuestaCsatRepository.findById(30L)).thenReturn(Optional.of(encuesta));
    });

    IllegalArgumentException error =
        Allure.step("2. Intentar enviar el comentario excedido", () -> {
          return assertThrows(
                IllegalArgumentException.class,
                () -> portalTicketService.responderEncuestaCsat(
                    30L, 5, comentario, cuenta));
        });

    Allure.step("3. Verificar que no se guarde la respuesta", () ->
        verifyNoInteractions(respuestaCsatRepository));

    adjuntar(
        "Resultado de validación de comentario",
        "text/plain",
        "Longitud recibida: " + comentario.length()
            + "\nLongitud máxima evaluada: 2000"
            + "\nResultado: comentario rechazado"
            + "\nExcepción: " + error.getClass().getSimpleName()
            + "\nRespuesta guardada: no");
  }

  private void adjuntar(String nombre, String tipo, String contenido) {
    Allure.addAttachment(nombre, tipo, contenido, ".txt");
  }

}
