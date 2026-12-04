package com.serviclient.crm.service;

import com.serviclient.crm.dto.PortalTicketDto;
import com.serviclient.crm.dto.TicketDto;
import com.serviclient.crm.entity.*;
import com.serviclient.crm.entity.enums.CategoriaTicket;
import com.serviclient.crm.entity.enums.EstadoEncuestaCsat;
import com.serviclient.crm.entity.enums.EstadoTicket;
import com.serviclient.crm.entity.enums.PrioridadTicket;
import com.serviclient.crm.entity.enums.Rol;
import com.serviclient.crm.entity.enums.TipoMensajeTicket;
import com.serviclient.crm.repository.CategoriaTicketRepository;
import com.serviclient.crm.repository.ClienteRepository;
import com.serviclient.crm.repository.ConfiguracionSlaRepository;
import com.serviclient.crm.repository.ContactoRepository;
import com.serviclient.crm.repository.EncuestaCsatRepository;
import com.serviclient.crm.repository.EncuestaSatisfaccionRepository;
import com.serviclient.crm.repository.RespuestaCsatRepository;
import com.serviclient.crm.repository.TicketHistorialRepository;
import com.serviclient.crm.repository.TicketMensajeRepository;
import com.serviclient.crm.repository.TicketRepository;
import com.serviclient.crm.repository.UsuarioRepository;
import java.time.LocalDateTime;
import java.util.Random;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
/**
 * Servicio de lógica de negocio para la Mesa de Ayuda (Helpdesk).
 *
 * <p>Centraliza todas las operaciones del ciclo de vida de un ticket: creación con cálculo de SLA,
 * mensajería, asignación de agentes, cambios de estado/prioridad, cierre con CSAT y auditoría
 * automática.
 *
 * <p><b>Invariantes de negocio aplicadas:</b>
 *
 * <ul>
 *   <li>El número de ticket se genera automáticamente ({@code TK-XXXX}).
 *   <li>Los límites de SLA se calculan al crear el ticket según la {@link
 *       com.serviclient.crm.entity.ConfiguracionSla} de la empresa.
 *   <li>La primera respuesta solo se registra una vez.
 *   <li>Al cerrar un ticket se puede generar automáticamente una {@link
 *       com.serviclient.crm.entity.EncuestaCsat} pendiente.
 *   <li>Cada acción relevante se persiste en {@link com.serviclient.crm.entity.TicketHistorial}.
 * </ul>
 *
 * @author ServiClient Dev Team
 * @version 1.0.0
 * @see com.serviclient.crm.controller.TicketController
 * @see com.serviclient.crm.entity.Ticket
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TicketService implements ITicketService {

  private final TicketRepository ticketRepository;
  private final TicketMensajeRepository ticketMensajeRepository;
  private final TicketHistorialRepository ticketHistorialRepository;
  private final EncuestaSatisfaccionRepository encuestaSatisfaccionRepository;
  private final EncuestaCsatRepository encuestaCsatRepository;
  private final RespuestaCsatRepository respuestaCsatRepository;
  private final ClienteRepository clienteRepository;
  private final ContactoRepository contactoRepository;
  private final UsuarioRepository usuarioRepository;
  private final CategoriaTicketRepository categoriaTicketRepository;
  private final ConfiguracionSlaRepository configuracionSlaRepository;
  private final EmpresaService empresaService;
  private final HealthScoreService healthScoreService;
  private final NotificacionService notificacionService;
  private static final Random TICKET_RANDOM = new Random();
  private static final String CARPETA_UPLOADS = "uploads";
  private static final String SUBCARPETA_TICKETS = "tickets";
  private static final Pattern NOMBRE_FISICO_VALIDO = Pattern.compile("^[a-zA-Z0-9._-]+$");
  private static final Pattern CARACTERES_PROHIBIDOS_HEADER = Pattern.compile("[\\r\\n\"\\\\/\\p{Cntrl}]");
  private static final Map<String, MediaType> TIPOS_MEDIA_INLINE_PERMITIDOS =
      Map.of(
          "image/png", MediaType.IMAGE_PNG,
          "image/jpeg", MediaType.IMAGE_JPEG,
          "image/jpg", MediaType.IMAGE_JPEG,
          "application/pdf", MediaType.APPLICATION_PDF,
          "text/plain", MediaType.TEXT_PLAIN);
  /**
   * Calcula y retorna las métricas actuales de la mesa de ayuda para la empresa indicada.
   *
   * @param empresaId identificador de la empresa
   * @return {@link MetricasTickets} con conteos en tiempo real
   */
  @Transactional(readOnly = true)
  public MetricasTickets obtenerMetricas(Long empresaId) {
    long abiertos = ticketRepository.countByEmpresaIdAndEstado(empresaId, EstadoTicket.ABIERTO);
    long enProceso = ticketRepository.countByEmpresaIdAndEstado(empresaId, EstadoTicket.EN_PROCESO);
    long criticos =
        ticketRepository.countByEmpresaIdAndPrioridad(empresaId, PrioridadTicket.CRITICA);
    long pendientes = ticketRepository.countByEmpresaIdAndEstado(empresaId, EstadoTicket.PENDIENTE);
    long fueraDeSla = ticketRepository.countTicketsFueraDeSla(empresaId, LocalDateTime.now());

    return MetricasTickets.builder()
        .ticketsAbiertos(abiertos)
        .enProceso(enProceso)
        .criticos(criticos)
        .pendientes(pendientes)
        .fueraDeSla(fueraDeSla)
        .build();
  }

  /**
   * Lista tickets de una empresa aplicando filtros opcionales de búsqueda, estado, prioridad y
   * categoría. La páginación es manejada por el repositorio.
   *
   * @param empresaId identificador de la empresa
   * @param busqueda término libre de búsqueda (número de ticket o asunto); puede ser {@code null}
   * @param estado filtro de estado; puede ser {@code null} para todos los estados
   * @param prioridad filtro de prioridad; puede ser {@code null}
   * @param categoria filtro de categoría aplicado en memoria; puede ser {@code null}
   * @param pageable configuración de página y ordenamiento
   * @return página de tickets que cumplen los criterios
   */
  @Transactional(readOnly = true)
  public Page<Ticket> listarTickets(
      Long empresaId,
      String busqueda,
      EstadoTicket estado,
      PrioridadTicket prioridad,
      CategoriaTicket categoria,
      Pageable pageable) {
    return ticketRepository.buscarConFiltros(
        empresaId, busqueda, estado, prioridad, categoria, pageable);
  }

  /**
   * Obtiene un ticket por su identificador primario.
   *
   * @param id identificador del ticket
   * @return entidad {@link com.serviclient.crm.entity.Ticket} encontrada
   * @throws IllegalArgumentException si no existe un ticket con el {@code id} indicado
   */
  @Transactional(readOnly = true)
  public Ticket obtenerPorId(Long id) {
    return ticketRepository
        .findById(id)
        .orElseThrow(() -> new IllegalArgumentException("Ticket no encontrado con id: " + id));
  }

  @Transactional(readOnly = true)
  public Ticket obtenerPorIdYEmpresa(Long id, Long empresaId) {
    return ticketRepository
        .findByIdAndEmpresaId(id, empresaId)
        .orElseThrow(() -> {
          log.warn("Acceso rechazado a ticket. ticketId={}, empresaId={}", id, empresaId);

          return new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket no encontrado.");
        });
  }

  /**
   * Obtiene un ticket por su código alfanumérico (p.ej. {@code "TK-4029"}).
   *
   * @param codigo código único del ticket
   * @return entidad {@link com.serviclient.crm.entity.Ticket} encontrada
   * @throws IllegalArgumentException si no existe un ticket con el código indicado
   */
  @Transactional(readOnly = true)
  public Ticket obtenerPorCodigo(String codigo) {
    return ticketRepository
        .findByCodigo(codigo)
        .orElseThrow(
            () -> new IllegalArgumentException("Ticket no encontrado con código: " + codigo));
  }

  /**
   * Crea un nuevo ticket con cálculo automático de límites de SLA. Persiste el mensaje inicial, el
   * historial de creación y notifica al agente asignado.
   *
   * @param empresaId identificador de la empresa que crea el ticket
   * @param dto datos del nuevo ticket (cliente, asunto, prioridad, agente, etc.)
   * @param autor usuario autenticado que crea el ticket
   * @return entidad {@link com.serviclient.crm.entity.Ticket} persistida con número auto-generado
   * @throws IllegalArgumentException si el cliente o la empresa no existen
   */
  @Transactional
  public Ticket crearTicket(Long empresaId, TicketDto dto, Usuario autor) {
    Empresa empresa = empresaService.obtenerPorId(empresaId);
    Cliente cliente =
        clienteRepository
            .findById(dto.getClienteId())
            .orElseThrow(() -> new IllegalArgumentException("Cliente no encontrado"));
    if (cliente.getEmpresa() == null || !empresaId.equals(cliente.getEmpresa().getId())) {
      throw new IllegalArgumentException("El cliente no pertenece a la empresa actual.");
    }

    Contacto contacto = null;
    if (dto.getContactoId() != null) {
      contacto =
          contactoRepository
              .findById(dto.getContactoId())
              .orElseThrow(() -> new IllegalArgumentException("Contacto no encontrado"));

      if (contacto.getCliente() == null || !contacto.getCliente().getId().equals(cliente.getId())) {
        throw new IllegalArgumentException("El contacto no pertenece al cliente seleccionado.");
      }
    } else {
      contacto = cliente.getContactoPrincipal();
    }

    Usuario agente = null;
    if (dto.getAgenteId() != null) {
      agente =
          usuarioRepository
              .findById(dto.getAgenteId())
              .orElseThrow(() -> new IllegalArgumentException("Agente no encontrado"));

      if (agente.getEmpresa() == null || !empresaId.equals(agente.getEmpresa().getId())) {
        throw new IllegalArgumentException("El agente no pertenece a la empresa actual.");
      }
      if (agente.getRolEntity() == null
          || agente.getRol() != Rol.AGENTE
          || !Boolean.TRUE.equals(agente.getActivo())) {
        throw new IllegalArgumentException("Solo se pueden asignar agentes de soporte activos.");
      }
    }

    // Generar número de ticket TK-xxxx
    String numeroTicket = "TK-" + (4000 + TICKET_RANDOM.nextInt(5000));

    // Obtener o crear Categoría
    String catNombre =
        dto.getCategoria() != null ? dto.getCategoria().getEtiqueta() : "Soporte Técnico";
    CategoriaTicketEntity categoriaEntity =
        categoriaTicketRepository
            .findByEmpresaIdAndNombre(empresaId, catNombre)
            .orElseGet(() ->
                categoriaTicketRepository.save(
                    CategoriaTicketEntity.builder()
                        .empresa(empresa)
                        .nombre(catNombre)
                        .descripcion("Categoría " + catNombre)
                        .estado("ACTIVO")
                        .build()));

    LocalDateTime ahora = LocalDateTime.now();
    PrioridadTicket prioridad =
        dto.getPrioridad() != null ? dto.getPrioridad() : PrioridadTicket.MEDIA;

    // SLA según configuración
    int minutosResp = 120;
    int minutosResol = 1440;
    var slaConfig = configuracionSlaRepository.findByEmpresaIdAndPrioridad(empresaId, prioridad);
    if (slaConfig.isPresent()) {
      minutosResp = slaConfig.get().getTiempoRespuestaMinutos();
      minutosResol = slaConfig.get().getTiempoResolucionMinutos();
    }

    Ticket ticket =
        Ticket.builder()
            .numeroTicket(numeroTicket)
            .empresa(empresa)
            .cliente(cliente)
            .contacto(contacto)
            .categoriaEntity(categoriaEntity)
            .agente(agente)
            .asunto(dto.getAsunto())
            .descripcion(dto.getDescripcion())
            .prioridad(prioridad)
            .estado(EstadoTicket.ABIERTO)
            .createdAt(ahora)
            .slaRespuestaLimite(ahora.plusMinutes(minutosResp))
            .slaResolucionLimite(ahora.plusMinutes(minutosResol))
            .build();

    Ticket guardado = ticketRepository.save(ticket);
    log.info(
        "Ticket creado correctamente. ticketId={}, empresaId={}, prioridad={}",
        guardado.getId(),
        empresaId,
        prioridad);

    if (prioridad == PrioridadTicket.CRITICA) {
      log.warn("Ticket crítico registrado. ticketId={}, empresaId={}", guardado.getId(), empresaId);
    }

    // Mensaje inicial en la conversación
    String remitenteNombre =
        (contacto != null)
            ? contacto.getNombreCompleto()
            : (autor != null ? autor.getNombreCompleto() : "Cliente");
    TicketMensaje mensajeInicial =
        TicketMensaje.builder()
            .ticket(guardado)
            .usuario(autor)
            .contacto(contacto)
            .tipo(autor != null ? TipoMensajeTicket.AGENTE : TipoMensajeTicket.CLIENTE)
            .esInterno(false)
            .mensaje(dto.getDescripcion())
            .createdAt(ahora)
            .build();
    ticketMensajeRepository.save(mensajeInicial);

    // Registro de auditoría
    TicketHistorial hist =
        TicketHistorial.builder()
            .ticket(guardado)
            .usuario(autor)
            .tipoEvento("CREACION")
            .descripcion("Ticket creado: " + dto.getAsunto())
            .createdAt(ahora)
            .build();

    ticketHistorialRepository.save(hist);

    // Notificar si el ticket se creó con un agente asignado.
    if (agente != null) {
      notificacionService.notificarAsignacionTicket(guardado, agente);
    }

    healthScoreService.recalcularYActualizarHealthScore(cliente);
    return guardado;
  }

  @Transactional
  public TicketMensaje enviarMensaje(
      Long ticketId, Usuario autor, String contenido, boolean esNotaInterna) {
    Ticket ticket = obtenerPorId(ticketId);
    LocalDateTime ahora = LocalDateTime.now();

    // Si es la primera respuesta del agente, marcar SLA de 1ra respuesta
    if (!esNotaInterna && ticket.getFechaPrimeraRespuesta() == null) {
      ticket.setFechaPrimeraRespuesta(ahora);
      ticket.setEstado(EstadoTicket.EN_PROCESO);
      ticketRepository.save(ticket);
    }

    TicketMensaje mensaje =
        TicketMensaje.builder()
            .ticket(ticket)
            .usuario(autor)
            .tipo(TipoMensajeTicket.AGENTE)
            .esInterno(esNotaInterna)
            .mensaje(contenido)
            .createdAt(ahora)
            .build();

    TicketMensaje guardado = ticketMensajeRepository.save(mensaje);

    // Registro de historial si es mensaje público
    if (!esNotaInterna) {
      TicketHistorial hist =
          TicketHistorial.builder()
              .ticket(ticket)
              .usuario(autor)
              .tipoEvento("RESPUESTA")
              .descripcion(contenido.length() > 60 ? contenido.substring(0, 57) + "..." : contenido)
              .createdAt(ahora)
              .build();
      ticketHistorialRepository.save(hist);
    }

    return guardado;
  }

  @Transactional
  public void asignarAgente(Long ticketId, Long nuevoAgenteId, Usuario autor) {

    Ticket ticket = obtenerPorId(ticketId);

    Usuario nuevoAgente =
        usuarioRepository
            .findById(nuevoAgenteId)
            .orElseThrow(() -> new IllegalArgumentException("Agente no encontrado"));

    // Evitar asignar agentes de otra empresa.
    if (!ticket.getEmpresa().getId().equals(nuevoAgente.getEmpresa().getId())) {
      throw new IllegalArgumentException("El agente no pertenece a la empresa del ticket.");
    }

    if (nuevoAgente.getRolEntity() == null
        || nuevoAgente.getRol() != Rol.AGENTE
        || !Boolean.TRUE.equals(nuevoAgente.getActivo())) {
      throw new IllegalArgumentException("Solo se pueden asignar agentes de soporte activos.");
    }

    // Evitar notificaciones si el agente no cambió.
    if (ticket.getAgente() != null && ticket.getAgente().getId().equals(nuevoAgenteId)) {
      return;
    }

    // Actualizar agente asignado.
    ticket.setAgente(nuevoAgente);
    ticketRepository.save(ticket);

    // Registrar historial.
    TicketHistorial hist =
        TicketHistorial.builder()
            .ticket(ticket)
            .usuario(autor)
            .tipoEvento("ASIGNACION")
            .valorNuevo(nuevoAgente.getNombreCompleto())
            .descripcion("Ticket asignado a " + nuevoAgente.getNombreCompleto())
            .createdAt(LocalDateTime.now())
            .build();

    ticketHistorialRepository.save(hist);

    // Generar notificaciones reales.
    notificacionService.notificarAsignacionTicket(ticket, nuevoAgente);
  }

  @Transactional
  public void cambiarEstadoYPrioridad(
      Long ticketId,
      EstadoTicket nuevoEstado,
      PrioridadTicket nuevaPrioridad,
      String comentario,
      Usuario autor) {
    Ticket ticket = obtenerPorId(ticketId);
    LocalDateTime ahora = LocalDateTime.now();

    boolean huboCambios =
        (nuevoEstado != null && nuevoEstado != ticket.getEstado())
            || (nuevaPrioridad != null && nuevaPrioridad != ticket.getPrioridad());

    if (nuevoEstado != null && nuevoEstado != ticket.getEstado()) {
      String anterior = ticket.getEstado().getEtiqueta();
      ticket.setEstado(nuevoEstado);
      if (nuevoEstado == EstadoTicket.RESUELTO && ticket.getFechaResolucion() == null) {
        ticket.setFechaResolucion(ahora);
      }
      TicketHistorial hist =
          TicketHistorial.builder()
              .ticket(ticket)
              .usuario(autor)
              .tipoEvento("ESTADO")
              .valorAnterior(anterior)
              .valorNuevo(nuevoEstado.getEtiqueta())
              .descripcion(
                  comentario != null && !comentario.isBlank()
                      ? comentario
                      : "Actualización manual de estado")
              .createdAt(ahora)
              .build();
      ticketHistorialRepository.save(hist);
    }

    if (nuevaPrioridad != null && nuevaPrioridad != ticket.getPrioridad()) {
      String anterior = ticket.getPrioridad().getEtiqueta();
      ticket.setPrioridad(nuevaPrioridad);
      TicketHistorial hist =
          TicketHistorial.builder()
              .ticket(ticket)
              .usuario(autor)
              .tipoEvento("PRIORIDAD")
              .valorAnterior(anterior)
              .valorNuevo(nuevaPrioridad.getEtiqueta())
              .descripcion("Ajuste de prioridad")
              .createdAt(ahora)
              .build();
      ticketHistorialRepository.save(hist);
    }

    ticketRepository.save(ticket);

    if (huboCambios) {
      notificacionService.notificarActualizacionTicket(ticket);
    }

    healthScoreService.recalcularYActualizarHealthScore(ticket.getCliente());
  }

  @Transactional
  public void cerrarTicket(
      Long ticketId, Boolean enviarCsat, String comentarioCierre, Usuario autor) {
    Ticket ticket = obtenerPorId(ticketId);
    LocalDateTime ahora = LocalDateTime.now();

    ticket.setEstado(EstadoTicket.CERRADO);
    ticket.setFechaCierre(ahora);
    if (ticket.getFechaResolucion() == null) {
      ticket.setFechaResolucion(ahora);
    }
    ticketRepository.save(ticket);

    TicketHistorial hist =
        TicketHistorial.builder()
            .ticket(ticket)
            .usuario(autor)
            .tipoEvento("CIERRE")
            .descripcion(
                Boolean.TRUE.equals(enviarCsat)
                    ? "Cierre de ticket con encuesta CSAT"
                    : "Cierre de ticket")
            .createdAt(ahora)
            .build();
    ticketHistorialRepository.save(hist);

    if (Boolean.TRUE.equals(enviarCsat)) {

      java.util.Optional<EncuestaCsat> encuestaExistente =
          encuestaCsatRepository.findByTicketId(ticketId);

      if (encuestaExistente.isPresent()) {

        EncuestaCsat encuesta = encuestaExistente.get();
        encuesta.setEstado(EstadoEncuestaCsat.PENDIENTE);
        encuesta.setFechaEnvio(ahora);
        encuesta.setFechaRespuesta(null);
        encuesta.setActiva(true);

        if (encuesta.getRespuesta() != null) {
          respuestaCsatRepository.delete(encuesta.getRespuesta());
          encuesta.setRespuesta(null);
        }

        encuestaCsatRepository.save(encuesta);
        log.info("Encuesta CSAT reiniciada para el ticket {}", ticketId);

      } else {
        EncuestaCsat nuevaEncuesta =
            EncuestaCsat.builder()
                .empresa(ticket.getEmpresa())
                .cliente(ticket.getCliente())
                .contacto(ticket.getContacto())
                .ticket(ticket)
                .estado(EstadoEncuestaCsat.PENDIENTE)
                .fechaEnvio(ahora)
                .fechaRespuesta(null)
                .activa(true)
                .build();

        encuestaCsatRepository.save(nuevaEncuesta);
        log.info("Nueva encuesta CSAT creada para el ticket {}", ticketId);
      }
    }

    healthScoreService.recalcularYActualizarHealthScore(ticket.getCliente());
  }

  @Override
  @Transactional
  public Ticket crearTicketDesdePortal(PortalTicketDto dto, CuentaPortal cuenta) {
    if (cuenta.getContacto() == null || cuenta.getContacto().getCliente() == null) {
      throw new IllegalArgumentException(
          "La cuenta del portal no tiene un contacto o cliente asociado.");
    }

    Contacto contacto = cuenta.getContacto();
    Cliente cliente = contacto.getCliente();
    Empresa empresa = cliente.getEmpresa();
    Long empresaId = empresa.getId();

    // Generar número de ticket alfanumérico TK-xxxx
    String numeroTicket = "TK-" + (4000 + TICKET_RANDOM.nextInt(5000));

    // Obtener o crear Categoría en BD
    String catNombre =
        dto.getCategoria() != null ? dto.getCategoria().getEtiqueta() : "Soporte Técnico";
    CategoriaTicketEntity categoriaEntity =
        categoriaTicketRepository
            .findByEmpresaIdAndNombre(empresaId, catNombre)
            .orElseGet(() ->
                categoriaTicketRepository.save(
                    CategoriaTicketEntity.builder()
                        .empresa(empresa)
                        .nombre(catNombre)
                        .descripcion("Categoría " + catNombre)
                        .estado("ACTIVO")
                        .build()));

    LocalDateTime ahora = LocalDateTime.now();
    PrioridadTicket prioridad =
        dto.getPrioridad() != null ? dto.getPrioridad() : PrioridadTicket.MEDIA;

    // Calcular SLA según configuración de la empresa
    int minutosResp = 120;
    int minutosResol = 1440;
    var slaConfig = configuracionSlaRepository.findByEmpresaIdAndPrioridad(empresaId, prioridad);
    if (slaConfig.isPresent()) {
      minutosResp = slaConfig.get().getTiempoRespuestaMinutos();
      minutosResol = slaConfig.get().getTiempoResolucionMinutos();
    }

    // Construir la entidad Ticket
    Ticket ticket =
        Ticket.builder()
            .numeroTicket(numeroTicket)
            .empresa(empresa)
            .cliente(cliente)
            .contacto(contacto)
            .categoriaEntity(categoriaEntity)
            .agente(null)
            .asunto(dto.getAsunto())
            .descripcion(dto.getDescripcion())
            .prioridad(prioridad)
            .estado(EstadoTicket.ABIERTO)
            .createdAt(ahora)
            .slaRespuestaLimite(ahora.plusMinutes(minutosResp))
            .slaResolucionLimite(ahora.plusMinutes(minutosResol))
            .build();

    Ticket guardado = ticketRepository.save(ticket);

    // Mensaje inicial del cliente
    TicketMensaje mensajeInicial =
        TicketMensaje.builder()
            .ticket(guardado)
            .usuario(null)
            .contacto(contacto)
            .tipo(TipoMensajeTicket.CLIENTE)
            .esInterno(false)
            .mensaje(dto.getDescripcion())
            .createdAt(ahora)
            .build();
    ticketMensajeRepository.save(mensajeInicial);

    // Historial
    TicketHistorial hist =
        TicketHistorial.builder()
            .ticket(guardado)
            .usuario(null)
            .tipoEvento("CREACION")
            .descripcion("Ticket creado desde el Portal por: " + contacto.getNombreCompleto())
            .createdAt(ahora)
            .build();
    ticketHistorialRepository.save(hist);

    healthScoreService.recalcularYActualizarHealthScore(cliente);
    return guardado;
  }

  @Override
  @Transactional(readOnly = true)
  public AdjuntoDescarga obtenerAdjuntoParaDescarga(
      Long ticketId, Long adjuntoId, Long empresaId) {

    Ticket ticket = obtenerPorIdYEmpresa(ticketId, empresaId);

    TicketAdjunto adjunto =
        ticket.getAdjuntos().stream()
            .filter(a -> adjuntoId.equals(a.getId()))
            .findFirst()
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Adjunto no encontrado."));

    Path rutaArchivo = resolverRutaSeguraAdjunto(ticket.getId(), adjuntoId, adjunto.getUrlArchivo());

    try {
      Resource recurso = new UrlResource(rutaArchivo.toUri());
      if (!recurso.exists() || !recurso.isReadable()) {
        throw new ResponseStatusException(
            HttpStatus.NOT_FOUND, "El archivo físico no está disponible en el servidor.");
      }

      MediaType mediaTypeSeguro = resolverMediaTypeSeguro(adjunto.getTipoArchivo());
      boolean previsualizable = !MediaType.APPLICATION_OCTET_STREAM.equals(mediaTypeSeguro);
      String nombreSeguro = sanitizarNombreArchivo(adjunto.getNombreArchivo());

      return new AdjuntoDescarga(recurso, nombreSeguro, mediaTypeSeguro, previsualizable);
    } catch (MalformedURLException ex) {
      log.error("URI inválida para adjunto. ticketId={}, adjuntoId={}", ticketId, adjuntoId, ex);
      throw new ResponseStatusException(
          HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo leer el archivo adjunto.");
    }
  }

  private Path resolverRutaSeguraAdjunto(Long ticketId, Long adjuntoId, String urlAlmacenada) {
    if (urlAlmacenada == null || urlAlmacenada.isBlank()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Adjunto no disponible.");
    }

    Path nombreArchivoPath = Paths.get(urlAlmacenada).getFileName();
    if (nombreArchivoPath == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Adjunto no disponible.");
    }

    String nombreFisico = nombreArchivoPath.toString();
    if (nombreFisico.contains("..") || !NOMBRE_FISICO_VALIDO.matcher(nombreFisico).matches()) {
      log.warn("Nombre físico de adjunto rechazado. ticketId={}, adjuntoId={}", ticketId, adjuntoId);
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Adjunto no disponible.");
    }

    Path directorioBase =
        Paths.get(CARPETA_UPLOADS, SUBCARPETA_TICKETS, String.valueOf(ticketId))
            .toAbsolutePath()
            .normalize();
    Path rutaArchivo = directorioBase.resolve(nombreFisico).normalize();

    if (!rutaArchivo.startsWith(directorioBase)
        || !Files.isRegularFile(rutaArchivo)
        || !Files.isReadable(rutaArchivo)) {
      log.warn(
          "Archivo físico inexistente o fuera del directorio permitido. ticketId={}, adjuntoId={}",
          ticketId,
          adjuntoId);
      throw new ResponseStatusException(
          HttpStatus.NOT_FOUND, "El archivo físico no está disponible en el servidor.");
    }

    return rutaArchivo;
  }

  private MediaType resolverMediaTypeSeguro(String tipoArchivo) {
    if (tipoArchivo == null || tipoArchivo.isBlank()) {
      return MediaType.APPLICATION_OCTET_STREAM;
    }
    String tipoNormalizado = tipoArchivo.split(";")[0].trim().toLowerCase(Locale.ROOT);
    return TIPOS_MEDIA_INLINE_PERMITIDOS.getOrDefault(
        tipoNormalizado, MediaType.APPLICATION_OCTET_STREAM);
  }

  private String sanitizarNombreArchivo(String nombreOriginal) {
    if (nombreOriginal == null || nombreOriginal.isBlank()) {
      return "archivo";
    }
    String limpio = CARACTERES_PROHIBIDOS_HEADER.matcher(nombreOriginal).replaceAll("_").trim();
    return limpio.isEmpty() ? "archivo" : limpio;
  }
}
