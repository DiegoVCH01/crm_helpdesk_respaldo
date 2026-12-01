package com.serviclient.crm.config;

import com.serviclient.crm.entity.*;
import com.serviclient.crm.entity.enums.*;
import com.serviclient.crm.repository.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inicializador de datos semilla coherentes con el esquema JPA, el Dashboard principal y las reglas
 * de cálculo real de {@code HealthScoreService} y {@code RenovacionService}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

  private static final String ESTADO_ACTIVO = "ACTIVO";
  private static final String PAIS_PERU = "Perú";
  private static final String CIUDAD_LIMA = "Lima";
  private static final String IP_LOCAL = "127.0.0.1";

  private final EmpresaRepository empresaRepository;
  private final RolRepository rolRepository;
  private final PermisoRepository permisoRepository;
  private final UsuarioRepository usuarioRepository;
  private final ServicioRepository servicioRepository;
  private final ClienteRepository clienteRepository;
  private final ContactoRepository contactoRepository;
  private final ClienteServicioRepository clienteServicioRepository;
  private final CategoriaTicketRepository categoriaTicketRepository;
  private final ConfiguracionSlaRepository configuracionSlaRepository;
  private final ConfiguracionCsatRepository configuracionCsatRepository;
  private final ConfiguracionHealthScoreRepository configuracionHealthScoreRepository;
  private final TicketRepository ticketRepository;
  private final TicketMensajeRepository ticketMensajeRepository;
  private final TicketHistorialRepository ticketHistorialRepository;
  private final RenovacionRepository renovacionRepository;
  private final RenovacionSeguimientoRepository renovacionSeguimientoRepository;
  private final EncuestaCsatRepository encuestaCsatRepository;
  private final RespuestaCsatRepository respuestaCsatRepository;
  private final EncuestaSatisfaccionRepository encuestaSatisfaccionRepository;
  private final HealthScoreHistorialRepository healthScoreHistorialRepository;
  private final InteraccionRepository interaccionRepository;
  private final NotificacionRepository notificacionRepository;
  private final AuditoriaRepository auditoriaRepository;
  private final PasswordEncoder passwordEncoder;

  @Override
  @Transactional
  public void run(String... args) {
    log.info("Verificando estado inicial de la base de datos...");

    LocalDateTime ahora = LocalDateTime.now();
    LocalDate hoy = LocalDate.now();
    String hashDemo = passwordEncoder.encode("admin123");

    // 1. Empresa Principal
    Empresa empresa =
        empresaRepository
            .findFirstByOrderByIdAsc()
            .orElseGet(
                () ->
                    empresaRepository.save(
                        Empresa.builder()
                            .nombreComercial("ServiClient")
                            .razonSocial("ServiClient Cloud Solutions S.A.C.")
                            .ruc("20601234567")
                            .industria("Tecnología & SaaS")
                            .tamanoEmpresa("50-200")
                            .pais(PAIS_PERU)
                            .ciudad(CIUDAD_LIMA)
                            .direccion("Av. Javier Prado Este 4200, San Isidro")
                            .sitioWeb("https://serviclient.com")
                            .zonaHoraria("America/Lima")
                            .estado("ACTIVA")
                            .build()));

    // 2. Permisos y Roles (diferenciados por módulo)
    Set<Permiso> todosPermisos = inicializarPermisos();

    Set<Permiso> permisosAgente =
        todosPermisos.stream()
            .filter(
                p ->
                    "TICKETS".equals(p.getModulo())
                        || ("CLIENTES".equals(p.getModulo()) && "VER".equals(p.getAccion()))
                        || ("CSAT".equals(p.getModulo()) && "VER".equals(p.getAccion())))
            .collect(Collectors.toSet());

    Set<Permiso> permisosSupervisor =
        todosPermisos.stream()
            .filter(
                p ->
                    !"CONFIGURACION".equals(p.getModulo())
                        && !"ELIMINAR".equals(p.getAccion()))
            .collect(Collectors.toSet());

    RolEntity rolAdmin =
        obtenerOCrearRol(
            "Administrador", "Acceso total y configuración del sistema", todosPermisos);
    RolEntity rolAgente =
        obtenerOCrearRol(
            "Agente de Soporte",
            "Atención y resolución de tickets e incidencias",
            permisosAgente);
    RolEntity rolSupervisor =
        obtenerOCrearRol(
            "Supervisor Customer Success",
            "Gestión de salud de clientes, CSAT y renovaciones",
            permisosSupervisor);

    // 3. Usuarios internos (Admin + 5 agentes exactos)
    Usuario admin =
        usuarioRepository
            .findByEmail("admin@serviclient.com")
            .map(
                u -> {
                  u.setPassword(hashDemo);
                  u.setEstado(ESTADO_ACTIVO);
                  u.setDebeCambiarPassword(false);
                  u.setRolEntity(rolAdmin);
                  u.setNombre("Juan");
                  u.setApellido("Pérez");
                  return usuarioRepository.save(u);
                })
            .orElseGet(
                () ->
                    usuarioRepository.save(
                        Usuario.builder()
                            .empresa(empresa)
                            .rolEntity(rolAdmin)
                            .nombre("Juan")
                            .apellido("Pérez")
                            .email("admin@serviclient.com")
                            .password(hashDemo)
                            .telefono("+51 987 654 321")
                            .estado(ESTADO_ACTIVO)
                            .debeCambiarPassword(false)
                            .ultimoAcceso(ahora)
                            .build()));

    Usuario carlos =
        obtenerOCrearUsuario(
            empresa,
            rolAgente,
            "Carlos",
            "Ruiz",
            "carlos.ruiz@serviclient.com",
            "+51 981 111 222",
            hashDemo,
            ahora.minusHours(2));

    Usuario cristofer =
        obtenerOCrearUsuario(
            empresa,
            rolAgente,
            "Cristofer",
            "Silva",
            "cristofer.silva@serviclient.com",
            "+51 982 333 444",
            hashDemo,
            ahora.minusHours(1));

    Usuario javier =
        obtenerOCrearUsuario(
            empresa,
            rolAgente,
            "Javier",
            "Ramos",
            "javier.ramos@serviclient.com",
            "+51 985 999 000",
            hashDemo,
            ahora.minusMinutes(15));

    Usuario laura =
        obtenerOCrearUsuario(
            empresa,
            rolSupervisor,
            "Laura",
            "Mendoza",
            "laura.mendoza@serviclient.com",
            "+51 983 555 666",
            hashDemo,
            ahora.minusMinutes(30));

    Usuario maria =
        obtenerOCrearUsuario(
            empresa,
            rolAgente,
            "María",
            "López",
            "maria.lopez@serviclient.com",
            "+51 984 777 888",
            hashDemo,
            ahora.minusHours(3));

    // 4. Catálogo de 6 Servicios (exactos a Gestión de Servicios)
    Servicio srvAi =
        obtenerOCrearServicio(
            empresa,
            "SRV-AI",
            "Analítica Avanzada & IA",
            "Módulo de analítica predictiva y dashboards ejecutivos");
    Servicio srvCrm =
        obtenerOCrearServicio(
            empresa,
            "SRV-CRM",
            "CRM Ventas Pro",
            "Gestión de relaciones comerciales y pipeline de ventas");
    Servicio srvErp =
        obtenerOCrearServicio(
            empresa,
            "SRV-ERP",
            "ERP Cloud Enterprise",
            "Sistema integral de planificación de recursos empresariales en la nube");
    Servicio srvHelpdesk =
        obtenerOCrearServicio(
            empresa,
            "SRV-HD",
            "Helpdesk Omni-channel",
            "Plataforma de soporte y atención a usuarios multicanal");
    Servicio srvModuloAnalytics =
        obtenerOCrearServicio(
            empresa,
            "SRV-ANL",
            "Módulo Analytics",
            "Tableros BI y visualización de indicadores en tiempo real");
    Servicio srvSoportePremium =
        obtenerOCrearServicio(
            empresa,
            "SRV-SP24",
            "Soporte Premium 24/7",
            "Mesa de ayuda dedicada con SLA prioritario garantizado");

    // 5. Categorías de Tickets
    CategoriaTicketEntity catSoporte =
        obtenerOCrearCategoria(
            empresa, "Soporte Técnico", "Problemas y consultas de operación técnica");
    CategoriaTicketEntity catFacturacion =
        obtenerOCrearCategoria(
            empresa, "Facturación & Cobranzas", "Consultas de pagos, recibos y contratos");
    CategoriaTicketEntity catOnboarding =
        obtenerOCrearCategoria(
            empresa, "Capacitación & Onboarding", "Entrenamiento e inducción para nuevos usuarios");
    CategoriaTicketEntity catFeature =
        obtenerOCrearCategoria(
            empresa, "Solicitud de Feature", "Requerimientos y mejoras solicitadas");
    CategoriaTicketEntity catCritica =
        obtenerOCrearCategoria(
            empresa, "Incidencia Crítica", "Interrupción de servicios críticos");

    // 6. Configuraciones de SLA, CSAT y Health Score
    inicializarConfiguraciones(empresa);

    // Evitar duplicación si ya existen clientes y tickets
    if (clienteRepository.count() >= 5 && ticketRepository.count() >= 5) {
      log.info("[✓] Base de datos ya contiene datos semilla de clientes y tickets.");
      return;
    }

    log.info("Sembrando cartera de clientes, contratos, tickets, CSAT, renovaciones e interacciones...");

    // =========================================================================
    // 7. CLIENTES, CONTACTOS Y SERVICIOS CONTRATADOS
    // =========================================================================

    // Cliente 1: TechCorp Industries -> Health Score real = 45 (EN_RIESGO)
    Cliente c1 =
        crearCliente(
            empresa,
            cristofer,
            "TechCorp Industries",
            "TechCorp Industries S.A.C.",
            "20554433221",
            "Tecnología & SaaS",
            "200-500",
            CIUDAD_LIMA,
            "Av. Canaval y Moreyra 480, San Isidro",
            "https://techcorp.pe",
            ahora.minusMonths(11));
    Contacto cont1 =
        crearContacto(
            c1, "Roberto", "Gómez", "CTO", "roberto.gomez@techcorp.pe", "+51 999 111 222", true);
    crearContacto(
        c1,
        "Valeria",
        "Paredes",
        "Coordinadora TI",
        "valeria.paredes@techcorp.pe",
        "+51 999 111 223",
        false);
    ClienteServicio cs1 =
        crearClienteServicio(c1, srvErp, hoy.minusMonths(12).plusDays(6), hoy.plusDays(6));

    // Cliente 2: Global Logistics SA -> Health Score real = 95 (SALUDABLE)
    Cliente c2 =
        crearCliente(
            empresa,
            carlos,
            "Global Logistics SA",
            "Global Logistics del Perú S.A.",
            "20443322110",
            "Logística & Transporte",
            "100-250",
            "Callao",
            "Av. Elmer Faucett 2050, Callao",
            "https://globallogistics.pe",
            ahora.minusMonths(11));
    Contacto cont2 =
        crearContacto(
            c2,
            "Mariana",
            "Vargas",
            "Gerente de Operaciones",
            "m.vargas@globallogistics.pe",
            "+51 988 222 333",
            true);
    crearContacto(
        c2,
        "Esteban",
        "Quispe",
        "Analista Logístico",
        "e.quispe@globallogistics.pe",
        "+51 988 222 334",
        false);
    ClienteServicio cs2 =
        crearClienteServicio(
            c2, srvSoportePremium, hoy.minusMonths(11).plusDays(25), hoy.plusDays(25));

    // Cliente 3: Grupo Financiero Sur -> Health Score real = 100 (SALUDABLE)
    Cliente c3 =
        crearCliente(
            empresa,
            maria,
            "Grupo Financiero Sur",
            "Grupo Financiero del Sur S.A.A.",
            "20112233445",
            "Banca & Finanzas",
            "1000+",
            CIUDAD_LIMA,
            "Av. Las Begonias 450, San Isidro",
            "https://grupofinancierosur.pe",
            ahora.minusMonths(10));
    Contacto cont3 =
        crearContacto(
            c3,
            "Luis",
            "Morales",
            "Director de Analítica",
            "l.morales@grupofinancierosur.pe",
            "+51 977 333 444",
            true);
    crearContacto(
        c3,
        "Camila",
        "Rojas",
        "Líder BI",
        "c.rojas@grupofinancierosur.pe",
        "+51 977 333 445",
        false);
    ClienteServicio cs3 =
        crearClienteServicio(
            c3, srvModuloAnalytics, hoy.minusMonths(11).plusDays(5), hoy.plusDays(35));

    // Cliente 4: NovaTech Industries -> Health Score real = 75 (EN_OBSERVACION)
    Cliente c4 =
        crearCliente(
            empresa,
            carlos,
            "NovaTech Industries",
            "NovaTech Innovations S.A.C.",
            "20998877665",
            "Manufactura Inteligente",
            "250-500",
            CIUDAD_LIMA,
            "Av. Argentina 3080, Cercado de Lima",
            "https://novatech.pe",
            ahora.minusMonths(10));
    Contacto cont4 =
        crearContacto(
            c4,
            "Andrés",
            "Castillo",
            "Jefe de Producción TI",
            "a.castillo@novatech.pe",
            "+51 966 444 555",
            true);
    ClienteServicio cs4 =
        crearClienteServicio(c4, srvErp, hoy.minusMonths(10).plusDays(15), hoy.plusDays(45));

    // Cliente 5: InnovaSoft -> Health Score real = 100 (SALUDABLE)
    Cliente c5 =
        crearCliente(
            empresa,
            laura,
            "InnovaSoft",
            "InnovaSoft Consulting S.A.C.",
            "20334455667",
            "Software & Consultoría",
            "50-100",
            CIUDAD_LIMA,
            "Calle Dean Valdivia 148, San Isidro",
            "https://innovasoft.pe",
            ahora.minusMonths(12));
    Contacto cont5 =
        crearContacto(
            c5,
            "Sofía",
            "Benítez",
            "Head of Digital",
            "s.benitez@innovasoft.pe",
            "+51 955 666 777",
            true);
    ClienteServicio cs5 =
        crearClienteServicio(c5, srvCrm, hoy.minusMonths(12), hoy.plusMonths(12));

    // Cliente 6: FinTech Solutions -> Health Score real = 100 (SALUDABLE)
    Cliente c6 =
        crearCliente(
            empresa,
            admin,
            "FinTech Solutions",
            "FinTech Solutions Latam S.A.C.",
            "20778899001",
            "Fintech & Pagos",
            "50-200",
            CIUDAD_LIMA,
            "Av. Pardo y Aliaga 640, San Isidro",
            "https://fintechsolutions.pe",
            ahora.minusDays(20));
    Contacto cont6 =
        crearContacto(
            c6,
            "Diego",
            "Vega",
            "Chief Product Officer",
            "d.vega@fintechsolutions.pe",
            "+51 944 555 666",
            true);
    ClienteServicio cs6 =
        crearClienteServicio(c6, srvErp, hoy.minusDays(20), hoy.plusDays(210));

    // Cliente 7: CloudNet Corp -> Health Score real = 100 (SALUDABLE)
    Cliente c7 =
        crearCliente(
            empresa,
            javier,
            "CloudNet Corp",
            "CloudNet Services del Perú S.A.",
            "20889900112",
            "Telecomunicaciones & Cloud",
            "500-1000",
            CIUDAD_LIMA,
            "Av. Javier Prado Este 2500, San Borja",
            "https://cloudnetcorp.pe",
            ahora.minusMonths(14));
    Contacto cont7 =
        crearContacto(
            c7,
            "Patricia",
            "Rivas",
            "Líder de Soporte TI",
            "p.rivas@cloudnetcorp.pe",
            "+51 933 444 555",
            true);
    ClienteServicio cs7 =
        crearClienteServicio(c7, srvHelpdesk, hoy.minusMonths(12), hoy.plusMonths(12));

    // Cliente 8: Retail Express Perú -> Health Score real = 70 (EN_OBSERVACION)
    Cliente c8 =
        crearCliente(
            empresa,
            carlos,
            "Retail Express Perú",
            "Retail Express Perú S.A.",
            "20123456789",
            "Retail & E-commerce",
            "100-250",
            CIUDAD_LIMA,
            "Av. Larco 743, Miraflores",
            "https://retailexpress.pe",
            ahora.minusMonths(11));
    Contacto cont8 =
        crearContacto(
            c8,
            "Julio",
            "Navarro",
            "Jefe de Mesa de Ayuda",
            "j.navarro@retailexpress.pe",
            "+51 922 333 444",
            true);
    ClienteServicio cs8 =
        crearClienteServicio(
            c8, srvHelpdesk, hoy.minusMonths(11).plusDays(24), hoy.plusDays(24));

    // Cliente 9: Banco Metropolitano -> Health Score real = 40 (EN_RIESGO)
    Cliente c9 =
        crearCliente(
            empresa,
            laura,
            "Banco Metropolitano",
            "Banco Metropolitano S.A.",
            "20665544332",
            "Banca Múltiple",
            "1000+",
            CIUDAD_LIMA,
            "Av. República de Panamá 3055, San Isidro",
            "https://bancometropolitano.pe",
            ahora.minusMonths(12));
    Contacto cont9 =
        crearContacto(
            c9,
            "Fernando",
            "Castro",
            "Gerente de Infraestructura",
            "f.castro@bancometropolitano.pe",
            "+51 911 222 333",
            true);
    crearContacto(
        c9,
        "Ricardo",
        "Salinas",
        "Arquitecto Cloud",
        "r.salinas@bancometropolitano.pe",
        "+51 911 222 334",
        false);
    ClienteServicio cs9 =
        crearClienteServicio(c9, srvCrm, hoy.minusMonths(12).plusDays(5), hoy.plusDays(5));

    // Cliente 10: Minera Los Andes -> Health Score real = 95 (SALUDABLE)
    Cliente c10 =
        crearCliente(
            empresa,
            cristofer,
            "Minera Los Andes",
            "Compañía Minera Los Andes S.A.C.",
            "20556677889",
            "Minería & Energía",
            "500-1000",
            "Arequipa",
            "Av. Cayma 600, Arequipa",
            "https://minerala.pe",
            ahora.minusMonths(6));
    Contacto cont10 =
        crearContacto(
            c10,
            "Lucía",
            "Salazar",
            "Jefa de Sistemas",
            "lucia.salazar@minerala.pe",
            "+51 900 111 222",
            true);
    ClienteServicio cs10 =
        crearClienteServicio(c10, srvAi, hoy.minusMonths(6), hoy.plusDays(180));

    // =========================================================================
    // 8. TICKETS, CONVERSACIONES, HISTORIAL Y ENCUESTAS CSAT
    //    (Asignados únicamente a agentes con Rol.AGENTE)
    // =========================================================================

    // TK-4029: Banco Metropolitano - CRITICA / ABIERTO
    LocalDateTime fT1 = ahora.minusMinutes(25);
    Ticket t1 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4029")
                .empresa(empresa)
                .cliente(c9)
                .contacto(cont9)
                .categoriaEntity(catCritica)
                .agente(carlos)
                .asunto("Falla en módulo de Facturación Electrónica SUNAT")
                .descripcion(
                    "No se pueden emitir comprobantes desde las 08:30 AM. Error HTTP 500 al"
                        + " comunicarse con el servicio web de SUNAT.")
                .prioridad(PrioridadTicket.CRITICA)
                .estado(EstadoTicket.ABIERTO)
                .createdAt(fT1)
                .slaRespuestaLimite(fT1.plusMinutes(30))
                .slaResolucionLimite(fT1.plusMinutes(240))
                .build());
    crearMensaje(
        t1,
        null,
        cont9,
        TipoMensajeTicket.CLIENTE,
        false,
        "No se pueden emitir comprobantes desde las 08:30 AM. Requerimos soporte inmediato.",
        fT1);
    crearMensaje(
        t1,
        carlos,
        null,
        TipoMensajeTicket.AGENTE,
        true,
        "Nota interna: verificando timeout del certificado digital en el conector SUNAT.",
        fT1.plusMinutes(10));
    crearHistorial(
        t1,
        admin,
        "CREACION",
        null,
        "Abierto",
        "Ticket crítico registrado y asignado a Carlos Ruiz",
        fT1);

    // TK-4030: NovaTech Industries - CRITICA / ABIERTO (Fuera de SLA)
    LocalDateTime fT2 = ahora.minusHours(5);
    Ticket t2 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4030")
                .empresa(empresa)
                .cliente(c4)
                .contacto(cont4)
                .categoriaEntity(catCritica)
                .agente(javier)
                .asunto("Interrupción en sincronización de inventarios y pasarela de pagos")
                .descripcion(
                    "Se detuvo la sincronización automática de stock entre almacén central y la"
                        + " pasarela de cobros.")
                .prioridad(PrioridadTicket.CRITICA)
                .estado(EstadoTicket.ABIERTO)
                .createdAt(fT2)
                .slaRespuestaLimite(fT2.plusMinutes(30))
                .slaResolucionLimite(fT2.plusMinutes(240))
                .build());
    crearMensaje(
        t2,
        null,
        cont4,
        TipoMensajeTicket.CLIENTE,
        false,
        "Requerimos revisión urgente del enlace de pagos y sincronización de almacén.",
        fT2);
    crearHistorial(
        t2,
        javier,
        "CREACION",
        null,
        "Abierto",
        "Ticket crítico asignado a Javier Ramos (Soporte L2)",
        fT2);

    // TK-4031: NovaTech Industries - MEDIA / EN_PROCESO
    LocalDateTime fT31 = ahora.minusHours(6);
    Ticket t31 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4031")
                .empresa(empresa)
                .cliente(c4)
                .contacto(cont4)
                .categoriaEntity(catSoporte)
                .agente(maria)
                .asunto("Ajuste de permisos en reportes de producción")
                .descripcion(
                    "Los supervisores de planta no visualizan el botón de descarga consolidada.")
                .prioridad(PrioridadTicket.MEDIA)
                .estado(EstadoTicket.EN_PROCESO)
                .createdAt(fT31)
                .slaRespuestaLimite(fT31.plusMinutes(120))
                .slaResolucionLimite(fT31.plusMinutes(1440))
                .fechaPrimeraRespuesta(fT31.plusMinutes(45))
                .build());
    crearMensaje(
        t31,
        null,
        cont4,
        TipoMensajeTicket.CLIENTE,
        false,
        "Los supervisores de turno no pueden exportar los reportes de planta.",
        fT31);
    crearMensaje(
        t31,
        maria,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Hola Andrés, ya estamos revisando la matriz de permisos del perfil Supervisor Planta.",
        fT31.plusMinutes(45));
    crearHistorial(
        t31, maria, "ESTADO", "Abierto", "En Proceso", "Primera respuesta enviada al cliente", fT31.plusMinutes(45));

    // TK-4028: Retail Express Perú - ALTA / EN_PROCESO
    LocalDateTime fT3 = ahora.minusHours(3);
    Ticket t3 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4028")
                .empresa(empresa)
                .cliente(c8)
                .contacto(cont8)
                .categoriaEntity(catSoporte)
                .agente(cristofer)
                .asunto("Lentitud en la generación de reportes consolidados")
                .descripcion(
                    "Los reportes mensuales de inventario tardan más de 10 minutos en exportar a"
                        + " Excel.")
                .prioridad(PrioridadTicket.ALTA)
                .estado(EstadoTicket.EN_PROCESO)
                .createdAt(fT3)
                .slaRespuestaLimite(fT3.plusMinutes(60))
                .slaResolucionLimite(fT3.plusMinutes(480))
                .fechaPrimeraRespuesta(fT3.plusMinutes(35))
                .build());
    crearMensaje(
        t3,
        null,
        cont8,
        TipoMensajeTicket.CLIENTE,
        false,
        "Los reportes consolidados tardan demasiado en generarse.",
        fT3);
    crearMensaje(
        t3,
        cristofer,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Hola Julio, estamos optimizando los índices de consulta en la base de datos.",
        fT3.plusMinutes(35));
    crearHistorial(
        t3,
        cristofer,
        "ESTADO",
        "Abierto",
        "En Proceso",
        "Diagnóstico de consulta iniciado por Cristofer Silva",
        fT3.plusMinutes(35));

    // TK-4032: TechCorp Industries - CRITICA / PENDIENTE
    LocalDateTime fT9 = ahora.minusHours(1);
    Ticket t9 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4032")
                .empresa(empresa)
                .cliente(c1)
                .contacto(cont1)
                .categoriaEntity(catCritica)
                .agente(cristofer)
                .asunto("Falla intermitente en sincronización de stock con almacén")
                .descripcion(
                    "Se detectan descalces de inventario en el turno noche tras el cierre de caja.")
                .prioridad(PrioridadTicket.CRITICA)
                .estado(EstadoTicket.PENDIENTE)
                .createdAt(fT9)
                .slaRespuestaLimite(fT9.plusMinutes(30))
                .slaResolucionLimite(fT9.plusMinutes(240))
                .fechaPrimeraRespuesta(fT9.plusMinutes(18))
                .build());
    crearMensaje(
        t9,
        null,
        cont1,
        TipoMensajeTicket.CLIENTE,
        false,
        "Volvimos a registrar diferencias de stock en el corte nocturno.",
        fT9);
    crearMensaje(
        t9,
        cristofer,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Hola Roberto, necesitamos el log del servidor ERP del turno noche para validar el lote.",
        fT9.plusMinutes(18));
    crearHistorial(
        t9,
        cristofer,
        "ESTADO",
        "En Proceso",
        "Pendiente",
        "A la espera de logs solicitados al cliente",
        fT9.plusMinutes(20));

    // TK-4035: Banco Metropolitano - ALTA / ABIERTO
    LocalDateTime fT10 = ahora.minusMinutes(20);
    Ticket t10 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4035")
                .empresa(empresa)
                .cliente(c9)
                .contacto(cont9)
                .categoriaEntity(catSoporte)
                .agente(javier)
                .asunto("Latencia en consultas de cartera de clientes corporativos")
                .descripcion(
                    "Tiempos de respuesta superiores a 2.5 segundos al filtrar cuentas en CRM.")
                .prioridad(PrioridadTicket.ALTA)
                .estado(EstadoTicket.ABIERTO)
                .createdAt(fT10)
                .slaRespuestaLimite(fT10.plusMinutes(60))
                .slaResolucionLimite(fT10.plusMinutes(480))
                .build());
    crearMensaje(
        t10,
        null,
        cont9,
        TipoMensajeTicket.CLIENTE,
        false,
        "Notamos lentitud persistente al abrir la vista 360 de cuentas corporativas.",
        fT10);
    crearHistorial(
        t10, javier, "CREACION", null, "Abierto", "Incidencia de rendimiento registrada", fT10);

    // TK-4038: Minera Los Andes - BAJA / ABIERTO
    LocalDateTime fT11 = ahora.minusHours(4);
    Ticket t11 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4038")
                .empresa(empresa)
                .cliente(c10)
                .contacto(cont10)
                .categoriaEntity(catFeature)
                .agente(maria)
                .asunto("Habilitación de tablero de control de sensores IoT")
                .descripcion(
                    "Solicitud para integrar telemetría de camiones autónomos en el módulo"
                        + " Analítica Avanzada & IA.")
                .prioridad(PrioridadTicket.BAJA)
                .estado(EstadoTicket.ABIERTO)
                .createdAt(fT11)
                .slaRespuestaLimite(fT11.plusMinutes(240))
                .slaResolucionLimite(fT11.plusMinutes(2880))
                .build());
    crearMensaje(
        t11,
        null,
        cont10,
        TipoMensajeTicket.CLIENTE,
        false,
        "¿Es posible habilitar un conector JSON para nuestra telemetría IoT?",
        fT11);
    crearHistorial(
        t11,
        maria,
        "CREACION",
        null,
        "Abierto",
        "Solicitud de nueva funcionalidad registrada",
        fT11);

    // TK-4016: Minera Los Andes - MEDIA / RESUELTO (en espera de cierre)
    LocalDateTime fT16 = ahora.minusDays(1);
    Ticket t16 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4016")
                .empresa(empresa)
                .cliente(c10)
                .contacto(cont10)
                .categoriaEntity(catOnboarding)
                .agente(cristofer)
                .asunto("Capacitación de alertas predictivas para analistas")
                .descripcion(
                    "Sesión de inducción sobre configuración de alertas automáticas en tableros.")
                .prioridad(PrioridadTicket.MEDIA)
                .estado(EstadoTicket.RESUELTO)
                .createdAt(fT16)
                .slaRespuestaLimite(fT16.plusMinutes(120))
                .slaResolucionLimite(fT16.plusMinutes(1440))
                .fechaPrimeraRespuesta(fT16.plusMinutes(25))
                .fechaResolucion(fT16.plusHours(5))
                .build());
    crearMensaje(
        t16,
        null,
        cont10,
        TipoMensajeTicket.CLIENTE,
        false,
        "Necesitamos capacitar a 4 analistas nuevos en alertas predictivas.",
        fT16);
    crearMensaje(
        t16,
        cristofer,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Sesión realizada y grabación compartida con el equipo de sistemas.",
        fT16.plusHours(5));
    crearHistorial(
        t16,
        cristofer,
        "ESTADO",
        "En Proceso",
        "Resuelto",
        "Capacitación completada satisfactoriamente",
        fT16.plusHours(5));

    // TK-4025: TechCorp Industries - MEDIA / CERRADO + CSAT 2/5
    LocalDateTime fT4 = ahora.minusDays(4);
    Ticket t4 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4025")
                .empresa(empresa)
                .cliente(c1)
                .contacto(cont1)
                .categoriaEntity(catSoporte)
                .agente(carlos)
                .asunto("Caída recurrente en carga masiva de órdenes ERP")
                .descripcion(
                    "La importación de órdenes de compra excede el tiempo límite en horas pico.")
                .prioridad(PrioridadTicket.MEDIA)
                .estado(EstadoTicket.CERRADO)
                .createdAt(fT4)
                .slaRespuestaLimite(fT4.plusMinutes(120))
                .slaResolucionLimite(fT4.plusMinutes(1440))
                .fechaPrimeraRespuesta(fT4.plusMinutes(90))
                .fechaResolucion(fT4.plusHours(20))
                .fechaCierre(fT4.plusHours(22))
                .build());
    crearMensaje(
        t4,
        null,
        cont1,
        TipoMensajeTicket.CLIENTE,
        false,
        "Las cargas masivas fallaron tres veces durante el cierre semanal.",
        fT4);
    crearMensaje(
        t4,
        carlos,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Se aplicó ajuste de memoria en el proceso batch y se validó la carga.",
        fT4.plusHours(20));
    crearHistorial(
        t4, carlos, "CIERRE", "Resuelto", "Cerrado", "Cierre de ticket con encuesta CSAT", fT4.plusHours(22));
    crearEncuestaRespondida(
        empresa,
        c1,
        cont1,
        t4,
        2,
        "La solución funcionó, pero la respuesta demoró demasiado para nuestro cierre.",
        fT4.plusHours(22),
        fT4.plusHours(26));

    // TK-4020: Banco Metropolitano - ALTA / CERRADO + CSAT 2/5
    LocalDateTime fT20 = ahora.minusDays(5);
    Ticket t20 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4020")
                .empresa(empresa)
                .cliente(c9)
                .contacto(cont9)
                .categoriaEntity(catSoporte)
                .agente(javier)
                .asunto("Error de sincronización en permisos LDAP de ejecutivos")
                .descripcion("Cuentas nuevas de agencia no sincronizaron su rol inicial en el CRM.")
                .prioridad(PrioridadTicket.ALTA)
                .estado(EstadoTicket.CERRADO)
                .createdAt(fT20)
                .slaRespuestaLimite(fT20.plusMinutes(60))
                .slaResolucionLimite(fT20.plusMinutes(480))
                .fechaPrimeraRespuesta(fT20.plusMinutes(55))
                .fechaResolucion(fT20.plusHours(9))
                .fechaCierre(fT20.plusHours(10))
                .build());
    crearMensaje(
        t20,
        null,
        cont9,
        TipoMensajeTicket.CLIENTE,
        false,
        "Los nuevos ejecutivos de agencia no logran ver su cartera en el CRM.",
        fT20);
    crearMensaje(
        t20,
        javier,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Se corrigió el mapeo de grupos LDAP y se forzó la resincronización.",
        fT20.plusHours(9));
    crearHistorial(
        t20, javier, "CIERRE", "Resuelto", "Cerrado", "Cierre de ticket con encuesta CSAT", fT20.plusHours(10));
    crearEncuestaRespondida(
        empresa,
        c9,
        cont9,
        t20,
        2,
        "El incidente impactó a dos agencias antes de ser resuelto.",
        fT20.plusHours(10),
        fT20.plusHours(15));

    // TK-4021: Retail Express Perú - MEDIA / CERRADO + CSAT 2/5
    LocalDateTime fT21 = ahora.minusDays(4);
    Ticket t21 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4021")
                .empresa(empresa)
                .cliente(c8)
                .contacto(cont8)
                .categoriaEntity(catFacturacion)
                .agente(maria)
                .asunto("Diferencia en facturación de licencias adicionales")
                .descripcion("El comprobante mensual incluyó dos usuarios dados de baja.")
                .prioridad(PrioridadTicket.MEDIA)
                .estado(EstadoTicket.CERRADO)
                .createdAt(fT21)
                .slaRespuestaLimite(fT21.plusMinutes(120))
                .slaResolucionLimite(fT21.plusMinutes(1440))
                .fechaPrimeraRespuesta(fT21.plusMinutes(100))
                .fechaResolucion(fT21.plusHours(18))
                .fechaCierre(fT21.plusHours(19))
                .build());
    crearMensaje(
        t21,
        null,
        cont8,
        TipoMensajeTicket.CLIENTE,
        false,
        "Solicitamos nota de crédito por dos licencias desactivadas el mes pasado.",
        fT21);
    crearMensaje(
        t21,
        maria,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Nota de crédito emitida y reflejada en su estado de cuenta.",
        fT21.plusHours(18));
    crearHistorial(
        t21, maria, "CIERRE", "Resuelto", "Cerrado", "Cierre de ticket con encuesta CSAT", fT21.plusHours(19));
    crearEncuestaRespondida(
        empresa,
        c8,
        cont8,
        t21,
        2,
        "El ajuste tomó demasiadas idas y vueltas administrativas.",
        fT21.plusHours(19),
        fT21.plusHours(23));

    // TK-4018: CloudNet Corp - MEDIA / CERRADO + CSAT 5/5
    LocalDateTime fT5 = ahora.minusDays(2);
    Ticket t5 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4018")
                .empresa(empresa)
                .cliente(c7)
                .contacto(cont7)
                .categoriaEntity(catSoporte)
                .agente(javier)
                .asunto("Ajuste en webhooks de monitoreo de enlaces de red")
                .descripcion(
                    "Configuración de reintentos exponenciales en webhooks de alertas de red.")
                .prioridad(PrioridadTicket.MEDIA)
                .estado(EstadoTicket.CERRADO)
                .createdAt(fT5)
                .slaRespuestaLimite(fT5.plusMinutes(120))
                .slaResolucionLimite(fT5.plusMinutes(1440))
                .fechaPrimeraRespuesta(fT5.plusMinutes(20))
                .fechaResolucion(fT5.plusHours(6))
                .fechaCierre(fT5.plusHours(7))
                .build());
    crearMensaje(
        t5,
        null,
        cont7,
        TipoMensajeTicket.CLIENTE,
        false,
        "Necesitamos habilitar reintentos en los webhooks de caídas de enlace.",
        fT5);
    crearMensaje(
        t5,
        javier,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Política de reintentos activada y probada en producción.",
        fT5.plusHours(6));
    crearHistorial(
        t5, javier, "CIERRE", "Resuelto", "Cerrado", "Cierre de ticket con encuesta CSAT", fT5.plusHours(7));
    crearEncuestaRespondida(
        empresa,
        c7,
        cont7,
        t5,
        5,
        "Muy rápida la atención del equipo de Javier.",
        fT5.plusHours(7),
        fT5.plusHours(10));

    // TK-4009: InnovaSoft - ALTA / CERRADO + CSAT 5/5
    LocalDateTime fT6 = ahora.minusDays(3);
    Ticket t6 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4009")
                .empresa(empresa)
                .cliente(c5)
                .contacto(cont5)
                .categoriaEntity(catSoporte)
                .agente(carlos)
                .asunto("Migración de contactos e historial comercial CRM")
                .descripcion(
                    "Sincronización completa de base de contactos e historial de oportunidades.")
                .prioridad(PrioridadTicket.ALTA)
                .estado(EstadoTicket.CERRADO)
                .createdAt(fT6)
                .slaRespuestaLimite(fT6.plusMinutes(60))
                .slaResolucionLimite(fT6.plusMinutes(480))
                .fechaPrimeraRespuesta(fT6.plusMinutes(12))
                .fechaResolucion(fT6.plusHours(4))
                .fechaCierre(fT6.plusHours(5))
                .build());
    crearMensaje(
        t6,
        null,
        cont5,
        TipoMensajeTicket.CLIENTE,
        false,
        "Requerimos apoyo para validar la migración del pipeline anual.",
        fT6);
    crearMensaje(
        t6,
        carlos,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Migración completada al 100% sin pérdida de registros.",
        fT6.plusHours(4));
    crearHistorial(
        t6, carlos, "CIERRE", "Resuelto", "Cerrado", "Cierre de ticket con encuesta CSAT", fT6.plusHours(5));
    crearEncuestaRespondida(
        empresa,
        c5,
        cont5,
        t6,
        5,
        "Excelente atención de Carlos, todo salió a la primera.",
        fT6.plusHours(5),
        fT6.plusHours(8));

    // TK-4014: Grupo Financiero Sur - MEDIA / CERRADO + CSAT 5/5
    LocalDateTime fT14 = ahora.minusDays(3);
    Ticket t14 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4014")
                .empresa(empresa)
                .cliente(c3)
                .contacto(cont3)
                .categoriaEntity(catOnboarding)
                .agente(maria)
                .asunto("Configuración de tablero ejecutivo de rentabilidad")
                .descripcion("Habilitación de vistas filtradas por sucursal en Módulo Analytics.")
                .prioridad(PrioridadTicket.MEDIA)
                .estado(EstadoTicket.CERRADO)
                .createdAt(fT14)
                .slaRespuestaLimite(fT14.plusMinutes(120))
                .slaResolucionLimite(fT14.plusMinutes(1440))
                .fechaPrimeraRespuesta(fT14.plusMinutes(15))
                .fechaResolucion(fT14.plusHours(5))
                .fechaCierre(fT14.plusHours(6))
                .build());
    crearMensaje(
        t14,
        null,
        cont3,
        TipoMensajeTicket.CLIENTE,
        false,
        "Necesitamos segmentar los indicadores BI por región sur y centro.",
        fT14);
    crearMensaje(
        t14,
        maria,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Filtros por sucursal configurados y validados con su equipo BI.",
        fT14.plusHours(5));
    crearHistorial(
        t14, maria, "CIERRE", "Resuelto", "Cerrado", "Cierre de ticket con encuesta CSAT", fT14.plusHours(6));
    crearEncuestaRespondida(
        empresa,
        c3,
        cont3,
        t14,
        5,
        "Excelente acompañamiento técnico de María.",
        fT14.plusHours(6),
        fT14.plusHours(9));

    // TK-4005: Global Logistics SA - MEDIA / CERRADO + CSAT 4/5
    LocalDateTime fT8 = ahora.minusDays(5);
    Ticket t8 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4005")
                .empresa(empresa)
                .cliente(c2)
                .contacto(cont2)
                .categoriaEntity(catFacturacion)
                .agente(cristofer)
                .asunto("Actualización de dirección fiscal en comprobantes")
                .descripcion(
                    "Se solicita actualizar la dirección fiscal en la plantilla de facturas.")
                .prioridad(PrioridadTicket.MEDIA)
                .estado(EstadoTicket.CERRADO)
                .createdAt(fT8)
                .slaRespuestaLimite(fT8.plusMinutes(120))
                .slaResolucionLimite(fT8.plusMinutes(1440))
                .fechaPrimeraRespuesta(fT8.plusMinutes(30))
                .fechaResolucion(fT8.plusHours(7))
                .fechaCierre(fT8.plusHours(8))
                .build());
    crearMensaje(
        t8,
        null,
        cont2,
        TipoMensajeTicket.CLIENTE,
        false,
        "Por favor actualizar nuestra dirección fiscal en las facturas electrónicas.",
        fT8);
    crearMensaje(
        t8,
        cristofer,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Plantilla fiscal actualizada y verificada en el portal de facturación.",
        fT8.plusHours(7));
    crearHistorial(
        t8, cristofer, "CIERRE", "Resuelto", "Cerrado", "Cierre de ticket con encuesta CSAT", fT8.plusHours(8));
    crearEncuestaRespondida(
        empresa,
        c2,
        cont2,
        t8,
        4,
        "Atención oportuna y clara.",
        fT8.plusHours(8),
        fT8.plusHours(12));

    // TK-4015: Minera Los Andes - BAJA / CERRADO + CSAT 5/5
    LocalDateTime fT15 = ahora.minusDays(6);
    Ticket t15 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4015")
                .empresa(empresa)
                .cliente(c10)
                .contacto(cont10)
                .categoriaEntity(catSoporte)
                .agente(cristofer)
                .asunto("Exportación programada de métricas semanales")
                .descripcion("Envío automático cada lunes del resumen ejecutivo de operaciones.")
                .prioridad(PrioridadTicket.BAJA)
                .estado(EstadoTicket.CERRADO)
                .createdAt(fT15)
                .slaRespuestaLimite(fT15.plusMinutes(240))
                .slaResolucionLimite(fT15.plusMinutes(2880))
                .fechaPrimeraRespuesta(fT15.plusMinutes(40))
                .fechaResolucion(fT15.plusHours(12))
                .fechaCierre(fT15.plusHours(13))
                .build());
    crearMensaje(
        t15,
        null,
        cont10,
        TipoMensajeTicket.CLIENTE,
        false,
        "Queremos programar el reporte ejecutivo todos los lunes a las 7 AM.",
        fT15);
    crearMensaje(
        t15,
        cristofer,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Tarea programada configurada y confirmada con envío de prueba.",
        fT15.plusHours(12));
    crearHistorial(
        t15, cristofer, "CIERRE", "Resuelto", "Cerrado", "Cierre de ticket con encuesta CSAT", fT15.plusHours(13));
    crearEncuestaRespondida(
        empresa,
        c10,
        cont10,
        t15,
        5,
        "Muy buen servicio y respuesta rápida.",
        fT15.plusHours(13),
        fT15.plusHours(16));

    // TK-4012: FinTech Solutions - BAJA / CERRADO + Encuesta CSAT PENDIENTE
    LocalDateTime fT7 = ahora.minusDays(2);
    Ticket t7 =
        crearTicket(
            Ticket.builder()
                .numeroTicket("TK-4012")
                .empresa(empresa)
                .cliente(c6)
                .contacto(cont6)
                .categoriaEntity(catFeature)
                .agente(maria)
                .asunto("Configuración de roles personalizados para módulo de conciliación")
                .descripcion(
                    "Restringir el acceso al módulo de conciliación para el perfil Operador.")
                .prioridad(PrioridadTicket.BAJA)
                .estado(EstadoTicket.CERRADO)
                .createdAt(fT7)
                .slaRespuestaLimite(fT7.plusMinutes(240))
                .slaResolucionLimite(fT7.plusMinutes(2880))
                .fechaPrimeraRespuesta(fT7.plusMinutes(30))
                .fechaResolucion(fT7.plusHours(8))
                .fechaCierre(fT7.plusHours(9))
                .build());
    crearMensaje(
        t7,
        null,
        cont6,
        TipoMensajeTicket.CLIENTE,
        false,
        "Deseamos limitar el acceso del perfil Operador en conciliación.",
        fT7);
    crearMensaje(
        t7,
        maria,
        null,
        TipoMensajeTicket.AGENTE,
        false,
        "Rol personalizado aplicado y guía de administración enviada.",
        fT7.plusHours(8));
    crearHistorial(
        t7, maria, "CIERRE", "Resuelto", "Cerrado", "Cierre de ticket con encuesta CSAT pendiente", fT7.plusHours(9));
    encuestaCsatRepository.save(
        EncuestaCsat.builder()
            .empresa(empresa)
            .cliente(c6)
            .contacto(cont6)
            .ticket(t7)
            .estado(EstadoEncuestaCsat.PENDIENTE)
            .fechaEnvio(fT7.plusHours(9))
            .fechaRespuesta(null)
            .activa(true)
            .build());

    // =========================================================================
    // 9. RENOVACIONES Y SEGUIMIENTOS (alineadas con ventanas de RenovacionService)
    // =========================================================================

    // < 30 días (4 renovaciones)
    Renovacion r1 =
        crearRenovacion(
            empresa,
            c1,
            cs1,
            cristofer,
            hoy.plusDays(6),
            30,
            EstadoRenovacion.EN_NEGOCIACION,
            null,
            "Negociación prioritaria: propuesta con 10% de descuento y refuerzo de SLA 24/7.");
    crearSeguimientoRenovacion(
        r1,
        cristofer,
        EstadoRenovacion.EN_NEGOCIACION,
        "Cliente revisando addendum contractual con su CTO tras incidente de carga ERP.",
        ahora.minusDays(2));
    crearSeguimientoRenovacion(
        r1,
        laura,
        EstadoRenovacion.EN_NEGOCIACION,
        "Sesión de seguimiento ejecutivo acordada para validar plan de estabilidad.",
        ahora.minusHours(18));

    Renovacion r2 =
        crearRenovacion(
            empresa,
            c9,
            cs9,
            laura,
            hoy.plusDays(5),
            30,
            EstadoRenovacion.EN_NEGOCIACION,
            null,
            "Cuenta crítica: reunión urgente con Gerencia de Infraestructura para asegurar renovación.");
    crearSeguimientoRenovacion(
        r2,
        laura,
        EstadoRenovacion.EN_NEGOCIACION,
        "Reunión de alineamiento de soporte prioritario sostenida con Fernando Castro.",
        ahora.minusDays(1));

    Renovacion r3 =
        crearRenovacion(
            empresa,
            c8,
            cs8,
            carlos,
            hoy.plusDays(24),
            30,
            EstadoRenovacion.PENDIENTE,
            null,
            "Preparar propuesta de renovación de Helpdesk junto con mejora de tiempos de reporte.");
    crearSeguimientoRenovacion(
        r3,
        carlos,
        EstadoRenovacion.PENDIENTE,
        "Contacto inicial enviado a Julio Navarro para agendar revisión de renovación.",
        ahora.minusDays(3));

    Renovacion r4 =
        crearRenovacion(
            empresa,
            c2,
            cs2,
            carlos,
            hoy.plusDays(25),
            30,
            EstadoRenovacion.PENDIENTE,
            null,
            "Contrato de Soporte Premium 24/7 listo para formalización comercial.");
    crearSeguimientoRenovacion(
        r4,
        carlos,
        EstadoRenovacion.PENDIENTE,
        "Propuesta económica compartida con Gerencia de Operaciones.",
        ahora.minusDays(2));

    // 31 a 90 días (2 renovaciones)
    Renovacion r5 =
        crearRenovacion(
            empresa,
            c3,
            cs3,
            maria,
            hoy.plusDays(35),
            60,
            EstadoRenovacion.PENDIENTE,
            null,
            "Evaluando expansión de licencias para el Módulo Analytics en nuevas sucursales.");
    crearSeguimientoRenovacion(
        r5,
        maria,
        EstadoRenovacion.PENDIENTE,
        "Reunión de revisión de uso trimestral programada con Luis Morales.",
        ahora.minusDays(4));

    crearRenovacion(
        empresa,
        c4,
        cs4,
        carlos,
        hoy.plusDays(45),
        60,
        EstadoRenovacion.PENDIENTE,
        null,
        "Coordinar demo de nuevas funciones del ERP tras estabilizar incidente crítico.");

    // > 90 días (2 pendientes)
    crearRenovacion(
        empresa,
        c10,
        cs10,
        cristofer,
        hoy.plusDays(180),
        60,
        EstadoRenovacion.PENDIENTE,
        null,
        "Contrato vigente de Analítica Avanzada & IA con alto nivel de adopción.");

    crearRenovacion(
        empresa,
        c6,
        cs6,
        admin,
        hoy.plusDays(210),
        60,
        EstadoRenovacion.PENDIENTE,
        null,
        "Cliente reciente en fase de adopción; renovación planificada para el próximo ciclo.");

    // Completadas (2 renovadas)
    Renovacion r9 =
        crearRenovacion(
            empresa,
            c5,
            cs5,
            laura,
            hoy.plusMonths(12),
            30,
            EstadoRenovacion.RENOVADO,
            hoy.minusDays(5),
            "Renovado por 12 meses adicionales con expansión de 30 puestos CRM.");
    crearSeguimientoRenovacion(
        r9,
        laura,
        EstadoRenovacion.RENOVADO,
        "Firma de contrato de renovación completada con Sofía Benítez.",
        ahora.minusDays(5));

    Renovacion r10 =
        crearRenovacion(
            empresa,
            c7,
            cs7,
            javier,
            hoy.plusMonths(12),
            30,
            EstadoRenovacion.RENOVADO,
            hoy.minusDays(15),
            "Renovado satisfactoriamente por 12 meses con SLA prioritario.");
    crearSeguimientoRenovacion(
        r10,
        javier,
        EstadoRenovacion.RENOVADO,
        "Contrato renovado y comunicado al equipo de Soporte TI de CloudNet Corp.",
        ahora.minusDays(15));

    // =========================================================================
    // 10. HEALTH SCORE HISTORIAL (100% coherente con fórmula de HealthScoreService)
    // =========================================================================
    registrarHealthScore(c1, 45, EstadoSaludCliente.EN_RIESGO, ahora.minusHours(1));
    registrarHealthScore(c2, 95, EstadoSaludCliente.SALUDABLE, ahora.minusHours(2));
    registrarHealthScore(c3, 100, EstadoSaludCliente.SALUDABLE, ahora.minusHours(2));
    registrarHealthScore(c4, 75, EstadoSaludCliente.EN_OBSERVACION, ahora.minusHours(1));
    registrarHealthScore(c5, 100, EstadoSaludCliente.SALUDABLE, ahora.minusHours(3));
    registrarHealthScore(c6, 100, EstadoSaludCliente.SALUDABLE, ahora.minusHours(3));
    registrarHealthScore(c7, 100, EstadoSaludCliente.SALUDABLE, ahora.minusHours(3));
    registrarHealthScore(c8, 70, EstadoSaludCliente.EN_OBSERVACION, ahora.minusHours(2));
    registrarHealthScore(c9, 40, EstadoSaludCliente.EN_RIESGO, ahora.minusMinutes(20));
    registrarHealthScore(c10, 95, EstadoSaludCliente.SALUDABLE, ahora.minusHours(2));

    // =========================================================================
    // 11. INTERACCIONES CON CLIENTES (tabla anteriormente vacía)
    // =========================================================================
    crearInteraccion(
        c1,
        laura,
        TipoInteraccion.REUNION,
        "Mesa de crisis y plan de estabilización ERP",
        "Se revisó con Roberto Gómez el plan de mitigación para sincronización nocturna y la propuesta de renovación.",
        ahora.minusDays(1));
    crearInteraccion(
        c2,
        carlos,
        TipoInteraccion.CORREO,
        "Envío de propuesta de renovación Soporte 24/7",
        "Se remitió cotización anual y resumen de cumplimiento SLA del último trimestre.",
        ahora.minusDays(2));
    crearInteraccion(
        c3,
        maria,
        TipoInteraccion.REUNION,
        "Revisión trimestral de indicadores BI (QBR)",
        "Presentación de adopción del Módulo Analytics; el cliente evalúa ampliar licencias.",
        ahora.minusDays(4));
    crearInteraccion(
        c4,
        carlos,
        TipoInteraccion.LLAMADA,
        "Llamada de seguimiento por incidente de pasarela",
        "Coordinación con Andrés Castillo para priorizar el ticket TK-4030 con Soporte L2.",
        ahora.minusHours(3));
    crearInteraccion(
        c5,
        laura,
        TipoInteraccion.SEGUIMIENTO,
        "Cierre exitoso de renovación anual",
        "Confirmación de ampliación de 30 licencias CRM y onboarding de nuevos vendedores.",
        ahora.minusDays(5));
    crearInteraccion(
        c6,
        admin,
        TipoInteraccion.REUNION,
        "Kickoff de implementación ERP Cloud",
        "Definición de hitos de puesta en marcha y capacitación inicial para equipo de producto.",
        ahora.minusDays(10));
    crearInteraccion(
        c7,
        javier,
        TipoInteraccion.CORREO,
        "Confirmación de renovación y mejoras en webhooks",
        "Se envió documentación técnica de reintentos automáticos tras la firma del nuevo periodo.",
        ahora.minusDays(2));
    crearInteraccion(
        c8,
        carlos,
        TipoInteraccion.LLAMADA,
        "Revisión de tiempos de exportación de reportes",
        "Se informó a Julio Navarro el avance de optimización de índices y ajuste de facturación.",
        ahora.minusHours(5));
    crearInteraccion(
        c9,
        laura,
        TipoInteraccion.REUNION,
        "Comité ejecutivo de continuidad operativa",
        "Seguimiento con Gerencia de Infraestructura sobre incidente SUNAT y renovación en curso.",
        ahora.minusHours(6));
    crearInteraccion(
        c10,
        cristofer,
        TipoInteraccion.NOTA,
        "Evaluación técnica de integración IoT",
        "El cliente solicitó evaluar conector de telemetría para su flota minera en Arequipa.",
        ahora.minusHours(4));

    // =========================================================================
    // 12. AUDITORÍA (con JSON válido en datos_anteriores / datos_nuevos)
    // =========================================================================
    crearAuditoria(
        empresa,
        javier,
        AccionAuditoria.INSERT,
        "TICKETS",
        t2.getId(),
        null,
        "{\"numeroTicket\":\"TK-4030\",\"cliente\":\"NovaTech Industries\",\"prioridad\":\"CRITICA\",\"estado\":\"ABIERTO\"}",
        ahora.minusMinutes(28));
    crearAuditoria(
        empresa,
        carlos,
        AccionAuditoria.INSERT,
        "ENCUESTAS_CSAT",
        t6.getId(),
        null,
        "{\"ticket\":\"TK-4009\",\"cliente\":\"InnovaSoft\",\"puntuacion\":5}",
        ahora.minusHours(2).minusMinutes(15));
    crearAuditoria(
        empresa,
        admin,
        AccionAuditoria.INSERT,
        "CLIENTES",
        c6.getId(),
        null,
        "{\"nombreComercial\":\"FinTech Solutions\",\"ruc\":\"20778899001\",\"estado\":\"ACTIVO\"}",
        ahora.minusHours(3).minusMinutes(50));
    crearAuditoria(
        empresa,
        cristofer,
        AccionAuditoria.UPDATE,
        "RENOVACIONES",
        r1.getId(),
        "{\"estado\":\"PENDIENTE\"}",
        "{\"estado\":\"EN_NEGOCIACION\",\"cliente\":\"TechCorp Industries\"}",
        ahora.minusDays(1).plusHours(4));
    crearAuditoria(
        empresa,
        javier,
        AccionAuditoria.UPDATE,
        "TICKETS",
        t5.getId(),
        "{\"estado\":\"RESUELTO\"}",
        "{\"estado\":\"CERRADO\",\"numeroTicket\":\"TK-4018\"}",
        ahora.minusDays(1).plusHours(2));
    crearAuditoria(
        empresa,
        admin,
        AccionAuditoria.LOGIN,
        "USUARIOS",
        admin.getId(),
        null,
        "{\"email\":\"admin@serviclient.com\",\"resultado\":\"EXITO\"}",
        ahora.minusMinutes(10));

    // =========================================================================
    // 13. NOTIFICACIONES
    // =========================================================================
    crearNotificacion(
        empresa,
        admin,
        TipoNotificacion.CLIENTE_EN_RIESGO,
        "Alerta: TechCorp Industries en Riesgo",
        "Health Score en 45 por ticket crítico abierto, CSAT bajo y renovación en 6 días.",
        "CLIENTE",
        c1.getId(),
        false,
        false,
        ahora.minusMinutes(40));
    crearNotificacion(
        empresa,
        laura,
        TipoNotificacion.CLIENTE_EN_RIESGO,
        "Alerta: Banco Metropolitano en Riesgo",
        "Health Score en 40 por incidencias abiertas y contrato por vencer en 5 días.",
        "CLIENTE",
        c9.getId(),
        false,
        false,
        ahora.minusMinutes(20));
    crearNotificacion(
        empresa,
        carlos,
        TipoNotificacion.TICKET_ASIGNADO,
        "Nuevo Ticket Crítico Asignado: TK-4029",
        "Se te asignó el ticket 'Falla en módulo de Facturación Electrónica SUNAT'.",
        "TICKET",
        t1.getId(),
        false,
        false,
        ahora.minusMinutes(25));
    crearNotificacion(
        empresa,
        javier,
        TipoNotificacion.SLA_INCUMPLIDO,
        "SLA Incumplido: TK-4030",
        "El ticket crítico de NovaTech Industries superó el plazo límite de resolución.",
        "TICKET",
        t2.getId(),
        false,
        false,
        ahora.minusHours(1));
    crearNotificacion(
        empresa,
        laura,
        TipoNotificacion.RENOVACION_PROXIMA,
        "Renovación próxima: Banco Metropolitano",
        "El contrato de CRM Ventas Pro vence en 5 días y continúa en negociación.",
        "RENOVACION",
        r2.getId(),
        false,
        false,
        ahora.minusHours(3));
    crearNotificacion(
        empresa,
        laura,
        TipoNotificacion.CSAT_BAJO,
        "CSAT Bajo recibido en TK-4025",
        "TechCorp Industries calificó la atención con 2/5 estrellas.",
        "TICKET",
        t4.getId(),
        true,
        false,
        ahora.minusDays(2));

    log.info(
        "[✓] Datos semilla inicializados con éxito: 10 clientes, 14 contactos, 15 tickets,"
            + " 8 encuestas CSAT, 10 renovaciones, 10 interacciones, 6 auditorías y 6 notificaciones.");
  }

  // ===========================================================================
  // MÉTODOS AUXILIARES
  // ===========================================================================

  private Set<Permiso> inicializarPermisos() {
    Set<Permiso> todosPermisos = new HashSet<>();
    if (permisoRepository.count() == 0) {
      String[] modulos = {"CLIENTES", "TICKETS", "RENOVACIONES", "CSAT", "CONFIGURACION"};
      String[] acciones = {"VER", "CREAR", "EDITAR", "ELIMINAR"};
      for (String modulo : modulos) {
        for (String accion : acciones) {
          Permiso permiso =
              Permiso.builder()
                  .nombre(modulo + "_" + accion)
                  .descripcion(
                      "Permite " + accion.toLowerCase() + " en el módulo " + modulo.toLowerCase())
                  .modulo(modulo)
                  .accion(accion)
                  .build();
          todosPermisos.add(permisoRepository.save(permiso));
        }
      }
    } else {
      todosPermisos.addAll(permisoRepository.findAll());
    }
    return todosPermisos;
  }

  private RolEntity obtenerOCrearRol(String nombre, String descripcion, Set<Permiso> permisos) {
    return rolRepository
        .findByNombre(nombre)
        .orElseGet(
            () ->
                rolRepository.save(
                    RolEntity.builder()
                        .nombre(nombre)
                        .descripcion(descripcion)
                        .estado(ESTADO_ACTIVO)
                        .permisos(permisos)
                        .build()));
  }

  private Usuario obtenerOCrearUsuario(
      Empresa empresa,
      RolEntity rol,
      String nombre,
      String apellido,
      String email,
      String telefono,
      String hashDemo,
      LocalDateTime ultimoAcceso) {
    return usuarioRepository
        .findByEmail(email)
        .orElseGet(
            () ->
                usuarioRepository.save(
                    Usuario.builder()
                        .empresa(empresa)
                        .rolEntity(rol)
                        .nombre(nombre)
                        .apellido(apellido)
                        .email(email)
                        .password(hashDemo)
                        .telefono(telefono)
                        .estado(ESTADO_ACTIVO)
                        .debeCambiarPassword(false)
                        .ultimoAcceso(ultimoAcceso)
                        .build()));
  }

  private Servicio obtenerOCrearServicio(
      Empresa empresa, String codigo, String nombre, String descripcion) {
    return servicioRepository
        .findByEmpresaIdAndCodigo(empresa.getId(), codigo)
        .orElseGet(
            () ->
                servicioRepository.save(
                    Servicio.builder()
                        .empresa(empresa)
                        .codigo(codigo)
                        .nombre(nombre)
                        .descripcion(descripcion)
                        .estado(ESTADO_ACTIVO)
                        .build()));
  }

  private CategoriaTicketEntity obtenerOCrearCategoria(
      Empresa empresa, String nombre, String descripcion) {
    return categoriaTicketRepository
        .findByEmpresaIdAndNombre(empresa.getId(), nombre)
        .orElseGet(
            () ->
                categoriaTicketRepository.save(
                    CategoriaTicketEntity.builder()
                        .empresa(empresa)
                        .nombre(nombre)
                        .descripcion(descripcion)
                        .estado(ESTADO_ACTIVO)
                        .build()));
  }

  private void inicializarConfiguraciones(Empresa empresa) {
    if (configuracionSlaRepository.count() == 0) {
      configuracionSlaRepository.save(
          ConfiguracionSla.builder()
              .empresa(empresa)
              .prioridad(PrioridadTicket.CRITICA)
              .tiempoRespuestaMinutos(30)
              .tiempoResolucionMinutos(240)
              .estado(ESTADO_ACTIVO)
              .build());
      configuracionSlaRepository.save(
          ConfiguracionSla.builder()
              .empresa(empresa)
              .prioridad(PrioridadTicket.ALTA)
              .tiempoRespuestaMinutos(60)
              .tiempoResolucionMinutos(480)
              .estado(ESTADO_ACTIVO)
              .build());
      configuracionSlaRepository.save(
          ConfiguracionSla.builder()
              .empresa(empresa)
              .prioridad(PrioridadTicket.MEDIA)
              .tiempoRespuestaMinutos(120)
              .tiempoResolucionMinutos(1440)
              .estado(ESTADO_ACTIVO)
              .build());
      configuracionSlaRepository.save(
          ConfiguracionSla.builder()
              .empresa(empresa)
              .prioridad(PrioridadTicket.BAJA)
              .tiempoRespuestaMinutos(240)
              .tiempoResolucionMinutos(2880)
              .estado(ESTADO_ACTIVO)
              .build());
    }

    if (configuracionCsatRepository.count() == 0) {
      configuracionCsatRepository.save(
          ConfiguracionCsat.builder()
              .empresa(empresa)
              .activo(true)
              .escalaMin(1)
              .escalaMax(5)
              .pregunta("¿Qué tan satisfecho estás con la atención recibida?")
              .mensajeAgradecimiento("Gracias por compartir tu opinión con ServiClient.")
              .build());
    }

    if (configuracionHealthScoreRepository.count() == 0) {
      configuracionHealthScoreRepository.save(
          ConfiguracionHealthScore.builder()
              .empresa(empresa)
              .pesoTickets(new BigDecimal("30.00"))
              .pesoCsat(new BigDecimal("30.00"))
              .pesoActividad(new BigDecimal("15.00"))
              .pesoRenovacion(new BigDecimal("25.00"))
              .rangoSaludableMin(80)
              .rangoObservacionMin(50)
              .estado(ESTADO_ACTIVO)
              .build());
    }
  }

  private Cliente crearCliente(
      Empresa empresa,
      Usuario responsable,
      String nombreComercial,
      String razonSocial,
      String ruc,
      String industria,
      String tamano,
      String ciudad,
      String direccion,
      String web,
      LocalDateTime createdAt) {
    return clienteRepository.save(
        Cliente.builder()
            .empresa(empresa)
            .responsable(responsable)
            .nombreComercial(nombreComercial)
            .razonSocial(razonSocial)
            .ruc(ruc)
            .industria(industria)
            .tamanoEmpresa(tamano)
            .pais(PAIS_PERU)
            .ciudad(ciudad)
            .direccion(direccion)
            .sitioWeb(web)
            .estado(ESTADO_ACTIVO)
            .createdAt(createdAt)
            .updatedAt(createdAt)
            .build());
  }

  private Contacto crearContacto(
      Cliente cliente,
      String nombre,
      String apellido,
      String cargo,
      String email,
      String telefono,
      boolean principal) {
    return contactoRepository.save(
        Contacto.builder()
            .cliente(cliente)
            .nombre(nombre)
            .apellido(apellido)
            .cargo(cargo)
            .email(email)
            .telefono(telefono)
            .esContactoPrincipal(principal)
            .estado(ESTADO_ACTIVO)
            .build());
  }

  private ClienteServicio crearClienteServicio(
      Cliente cliente, Servicio servicio, LocalDate inicio, LocalDate fin) {
    return clienteServicioRepository.save(
        ClienteServicio.builder()
            .cliente(cliente)
            .servicio(servicio)
            .fechaInicio(inicio)
            .fechaFin(fin)
            .estado(EstadoServicioCliente.ACTIVO)
            .build());
  }

  private Ticket crearTicket(Ticket ticket) {
    return ticketRepository.save(ticket);
  }

  private void crearMensaje(
      Ticket ticket,
      Usuario usuario,
      Contacto contacto,
      TipoMensajeTicket tipo,
      boolean esInterno,
      String mensaje,
      LocalDateTime fecha) {
    ticketMensajeRepository.save(
        TicketMensaje.builder()
            .ticket(ticket)
            .usuario(usuario)
            .contacto(contacto)
            .tipo(tipo)
            .esInterno(esInterno)
            .mensaje(mensaje)
            .createdAt(fecha)
            .build());
  }

  private void crearHistorial(
      Ticket ticket,
      Usuario usuario,
      String tipoEvento,
      String valorAnterior,
      String valorNuevo,
      String descripcion,
      LocalDateTime fecha) {
    ticketHistorialRepository.save(
        TicketHistorial.builder()
            .ticket(ticket)
            .usuario(usuario)
            .tipoEvento(tipoEvento)
            .valorAnterior(valorAnterior)
            .valorNuevo(valorNuevo)
            .descripcion(descripcion)
            .createdAt(fecha)
            .build());
  }

  private void crearEncuestaRespondida(
      Empresa empresa,
      Cliente cliente,
      Contacto contacto,
      Ticket ticket,
      int puntuacion,
      String comentario,
      LocalDateTime fechaEnvio,
      LocalDateTime fechaRespuesta) {
    EncuestaCsat encuesta =
        encuestaCsatRepository.save(
            EncuestaCsat.builder()
                .empresa(empresa)
                .cliente(cliente)
                .contacto(contacto)
                .ticket(ticket)
                .estado(EstadoEncuestaCsat.RESPONDIDA)
                .fechaEnvio(fechaEnvio)
                .fechaRespuesta(fechaRespuesta)
                .activa(true)
                .build());

    respuestaCsatRepository.save(
        RespuestaCsat.builder()
            .encuesta(encuesta)
            .puntuacion(puntuacion)
            .comentario(comentario)
            .createdAt(fechaRespuesta)
            .build());

    encuestaSatisfaccionRepository.save(
        EncuestaSatisfaccion.builder()
            .ticket(ticket)
            .cliente(cliente)
            .contacto(contacto)
            .puntuacion(puntuacion)
            .comentario(comentario)
            .fechaCreacion(fechaRespuesta)
            .build());
  }

  private Renovacion crearRenovacion(
      Empresa empresa,
      Cliente cliente,
      ClienteServicio clienteServicio,
      Usuario responsable,
      LocalDate vencimiento,
      int diasAlerta,
      EstadoRenovacion estado,
      LocalDate fechaRenovacion,
      String notas) {
    return renovacionRepository.save(
        Renovacion.builder()
            .empresa(empresa)
            .cliente(cliente)
            .clienteServicio(clienteServicio)
            .responsable(responsable)
            .fechaVencimiento(vencimiento)
            .diasAlerta(diasAlerta)
            .estado(estado)
            .fechaRenovacion(fechaRenovacion)
            .notas(notas)
            .build());
  }

  private void crearSeguimientoRenovacion(
      Renovacion renovacion,
      Usuario usuario,
      EstadoRenovacion estado,
      String comentario,
      LocalDateTime fecha) {
    renovacionSeguimientoRepository.save(
        RenovacionSeguimiento.builder()
            .renovacion(renovacion)
            .usuario(usuario)
            .estado(estado)
            .comentario(comentario)
            .fecha(fecha)
            .createdAt(fecha)
            .build());
  }

  private void registrarHealthScore(
      Cliente cliente, int puntaje, EstadoSaludCliente estadoSalud, LocalDateTime fechaCalculo) {
    BigDecimal base = BigDecimal.valueOf(puntaje).setScale(2, RoundingMode.HALF_UP);
    BigDecimal pTickets =
        base.multiply(new BigDecimal("0.30")).setScale(2, RoundingMode.HALF_UP);
    BigDecimal pCsat = base.multiply(new BigDecimal("0.30")).setScale(2, RoundingMode.HALF_UP);
    BigDecimal pActividad =
        base.multiply(new BigDecimal("0.15")).setScale(2, RoundingMode.HALF_UP);
    BigDecimal pRenovacion =
        base.multiply(new BigDecimal("0.25")).setScale(2, RoundingMode.HALF_UP);

    healthScoreHistorialRepository.save(
        HealthScoreHistorial.builder()
            .cliente(cliente)
            .puntaje(base)
            .estado(estadoSalud)
            .puntajeTickets(pTickets)
            .puntajeCsat(pCsat)
            .puntajeActividad(pActividad)
            .puntajeRenovacion(pRenovacion)
            .fechaCalculo(fechaCalculo)
            .createdAt(fechaCalculo)
            .build());
  }

  private void crearInteraccion(
      Cliente cliente,
      Usuario usuario,
      TipoInteraccion tipo,
      String titulo,
      String descripcion,
      LocalDateTime fecha) {
    interaccionRepository.save(
        Interaccion.builder()
            .cliente(cliente)
            .usuario(usuario)
            .tipo(tipo)
            .titulo(titulo)
            .descripcion(descripcion)
            .fechaInteraccion(fecha)
            .createdAt(fecha)
            .build());
  }

  private void crearAuditoria(
      Empresa empresa,
      Usuario usuario,
      AccionAuditoria accion,
      String entidad,
      Long registroId,
      String datosAnterioresJson,
      String datosNuevosJson,
      LocalDateTime fecha) {
    auditoriaRepository.save(
        Auditoria.builder()
            .empresa(empresa)
            .usuario(usuario)
            .accion(accion)
            .entidad(entidad)
            .registroId(registroId)
            .datosAnteriores(datosAnterioresJson)
            .datosNuevos(datosNuevosJson)
            .direccionIp(IP_LOCAL)
            .createdAt(fecha)
            .build());
  }

  private void crearNotificacion(
      Empresa empresa,
      Usuario usuario,
      TipoNotificacion tipo,
      String titulo,
      String mensaje,
      String entidadTipo,
      Long entidadId,
      boolean leida,
      boolean resuelta,
      LocalDateTime fecha) {
    notificacionRepository.save(
        Notificacion.builder()
            .empresa(empresa)
            .usuario(usuario)
            .tipo(tipo)
            .titulo(titulo)
            .mensaje(mensaje)
            .entidadTipo(entidadTipo)
            .entidadId(entidadId)
            .leida(leida)
            .resuelta(resuelta)
            .createdAt(fecha)
            .build());
  }
}