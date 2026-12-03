# DOCUMENTO DE ARQUITECTURA Y GUÍA TÉCNICA PARA DESARROLLADORES

**SERVICLIENT CRM HELPDESK v1.0.0**

---

## 1. 📌 VISIÓN GENERAL DEL SISTEMA

ServiClient CRM Helpdesk es una plataforma web empresarial diseñada para la gestión
integral de relaciones con clientes (CRM) y soporte post-venta (Helpdesk / Mesa de Ayuda)
en organizaciones B2B (Business-to-Business) que prestan servicios recurrentes.

Objetivos clave:

- Centralizar la gestión de clientes corporativos y contratos de servicios.
- Controlar el ciclo de vida de tickets de soporte con estricto seguimiento de acuerdos de nivel de servicio (SLA).
- Medir la satisfacción del cliente (CSAT) y calcular automáticamente un indicador de salud global (Health Score).
- Prevenir la fuga de clientes (Churn) identificando proactivamente contratos por vencer y cuentas en riesgo.

---

## 2. 🏛️ ARQUITECTURA DE SOFTWARE

### 2.1. Estilo Arquitectónico

- Patrón Arquitectónico: MVC por Capas (Model-View-Controller / N-Tier Architecture).
- Modelo de Datos: Multitenancy Lógico basado en discriminador de empresa (`empresa_id` en todas las tablas transaccionales).
- Renderizado: Server-Side Rendering (SSR) con Spring Boot + Thymeleaf.
- Estilo de Comunicación: HTTP / REST + Formularios web con protección CSRF.
- Documentación viva de APIs: OpenAPI 3.0 (Swagger UI).

### 2.2. Diagrama de Capas

```text
  +-----------------------------------------------------------------------+
  |                           CAPA DE PRESENTACIÓN                        |
  |  - Vistas Thymeleaf (HTML5 / Bootstrap 5 / Vanilla JS / Chart.js)     |
  |  - Swagger UI (/swagger-ui.html) & OpenAPI Endpoints (/v3/api-docs)   |
  +-----------------------------------------------------------------------+
                                     |
                                     v
  +-----------------------------------------------------------------------+
  |                          CAPA DE CONTROLADORES                        |
  |  - AuthController (Login, Logout, Wizard de Registro en 3 pasos)      |
  |  - ClienteController (Listado, Alta, Vista 360°, Contactos)           |
  |  - TicketController (Mesa de ayuda, Mensajes, SLAs, CSAT, Cierre)     |
  |  - RenovacionController (Alertas de vencimiento, Seguimientos)        |
  |  - GlobalControllerAdvice (@AuthenticationPrincipal, Menús activos)   |
  |  - TwoFactorController, PerfilController y PortalTicketController     |
  |  - MisTicketsController, PortalCuentaController y Notificaciones      |
  +-----------------------------------------------------------------------+
                                     |
                                     v
  +-----------------------------------------------------------------------+
  |                      CAPA DE SEGURIDAD (Spring Security)              |
  |  - SecurityConfig (BCrypt, CSRF, Rutas públicas vs protegidas)        |
  |  - CustomUserDetailsService & CustomUserDetails (Autenticación DB)    |
  |  - 2FA TOTP, control por roles, sesiones y cambio de contraseña       |
  +-----------------------------------------------------------------------+
                                     |
                                     v
  +-----------------------------------------------------------------------+
  |                        CAPA DE SERVICIOS / NEGOCIO                    |
  |  - ClienteService (CRUD, KPIs 360°, conteos por estado de salud)      |
  |  - TicketService (Ciclo de tickets, cálculo dinámico de SLA, CSAT)    |
  |  - RenovacionService (rangos <30d, 31-90d, >90d y ARR)                |
  |  - HealthScoreService (Motor de reglas y cálculo ponderado 0-100)     |
  |  - EmpresaService & UsuarioService (Onboarding y gestión de agentes)  |
  |  - NegociacionRenovacionService y PortalTicketService                 |
  |  - PasswordResetService, TotpService y NotificacionService            |
  +-----------------------------------------------------------------------+
                                     |
                                     v
  +-----------------------------------------------------------------------+
  |                     CAPA DE ACCESO A DATOS (Spring Data JPA)          |
  |  - Repositorios Spring Data JPA / Hibernate ORM                       |
  |  - Consultas derivadas por convención y consultas JPQL personalizadas |
  +-----------------------------------------------------------------------+
                                     |
                                     v
  +-----------------------------------------------------------------------+
  |                      CAPA DE BASE DE DATOS Y PERSISTENCIA             |
  |  - MySQL 8.x (Producción / Local) con integridad referencial          |
  |  - H2 en memoria (pruebas con perfil dev)                             |
  |  - DataInitializer (Poblado automatizado de datos semilla)            |
  +-----------------------------------------------------------------------+
```

---

## 3. 📦 ESTRUCTURA DE PAQUETES (src/main/java/com/serviclient/crm)

```text
com.serviclient.crm
├── config/
│   ├── DataInitializer.java        # Inicialización de datos de prueba
│   ├── OpenApiConfig.java          # Configuración global Swagger 3.0 / OpenAPI
│   └── security/
│       ├── CustomUserDetails.java  # Adaptador UserDetails con empresaId y rol
│       ├── CustomUserDetailsService.java # Carga de usuario por email
│       ├── SecurityConfig.java     # Filtros HTTP, BCrypt, CSRF, roles
│       ├── CambioPasswordPortalFilter.java   # Cambio obligatorio de clave
│       └── TwoFactorConstants.java # Atributos de sesión para 2FA
├── controller/
│   ├── AuthController.java         # Login y Wizard @SessionAttributes
│   ├── ClienteController.java      # Gestión de clientes y Vista 360°
│   ├── GlobalControllerAdvice.java # Variables globales a vistas Thymeleaf
│   ├── RenovacionController.java   # Panel, propuestas y seguimientos
│   ├── TicketController.java       # Mesa de ayuda y gestión de tickets
│   ├── TwoFactorController.java    # Configuración y verificación 2FA
│   ├── PerfilController.java       # Datos de perfil, contraseña y 2FA
│   ├── PortalTicketController.java # Incidencias del portal del cliente
│   ├── NotificacionController.java # Avisos de usuarios internos
│   └── portalusuario/               # Acceso y cuenta del portal externo
├── dto/
│   ├── ClienteDto.java             # Formulario de alta de cliente
│   ├── RegistroEmpresaDto.java     # Wizard de onboarding en 3 pasos
│   ├── TicketMensajeDto.java       # DTOs para mensajes, estados y seguimientos
│   └── ContactoForm.java          # Campos permitidos y validados de contacto
├── entity/
│   ├── Cliente.java / Contacto.java / ClienteServicio.java
│   ├── Empresa.java / RolEntity.java / Permiso.java / Usuario.java
│   ├── Servicio.java / CategoriaTicketEntity.java
│   ├── Ticket.java / TicketMensaje.java / TicketHistorial.java / TicketAdjunto.java
│   ├── EncuestaCsat.java / RespuestaCsat.java / Renovacion.java
│   ├── RenovacionSeguimiento.java / CuentaPortal.java / Notificacion.java
│   ├── Interaccion.java / HealthScoreHistorial.java
│   ├── ConfiguracionSla.java / ConfiguracionCsat.java / ConfiguracionHealthScore.java
│   └── enums/                      # Enumeraciones tipadas de dominio
├── repository/                     # Repositorios Spring Data JPA
└── service/                        # Lógica de negocio, CSAT, 2FA y correo
```

Pruebas automatizadas: src/test/java/com/serviclient/crm

---

## 4. 🧩 MÓDULOS DEL SISTEMA

### 4.1. Módulo de Autenticación y Onboarding de Empresa

- Autenticación: Basada en formulario estándar con Spring Security + BCrypt.
- Wizard de Registro (3 pasos en sesión):
  - Paso 1: Información de la Empresa (Razón social, RUC, industria, país).
  - Paso 2: Usuario Administrador Inicial (Nombre, email corporativo, contraseña).
  - Paso 3: Parámetros del Sistema (Umbrales SLA en horas, escala CSAT, factores Health Score).
- Aislamiento Multitenant: Cada transacción valida el `empresaId` del usuario autenticado.
- Verificación 2FA: Los usuarios internos configuran y verifican códigos TOTP (Google Authenticator).
- Recuperación de contraseña: Solicitud de enlace temporal por correo y cambio de clave.
- Gestión de sesión: Uso de `@SessionAttributes` para el registro en tres pasos y `SessionStatus.setComplete()` al finalizar correctamente.
- Perfiles internos: ADMIN, AGENTE y SUPERVISOR con accesos diferenciados según las funciones.

### 4.2. Módulo de Gestión de Clientes y Vista 360°

- Listado Paginado: Filtros dinámicos por nombre comercial y estado de salud (`SALUDABLE`, `OBSERVACION`, `EN_RIESGO`).
- Ficha 360° Integral (Tabs):
  - Resumen: KPIs clave (Health Score, CSAT promedio, ARR, días para renovación).
  - Factores de Riesgo: Desglose de penalizaciones detectadas por el motor de salud.
  - Tickets: Historial de solicitudes de soporte asociadas al cliente.
  - Contratos / Renovaciones: Fechas de vencimiento y montos pactados.
  - Contactos: Directorio de tomadores de decisiones y técnicos asignados.
  - Encuestas: Historial de respuestas CSAT con comentarios de clientes.
- Contactos: Alta, edición, principal, activación y restablecimiento de credenciales del portal.
- Validación: `ContactoForm` recibe solo nombre, apellido, cargo, correo y teléfono; el controlador usa `@Valid` y `BindingResult`.
- Exportación: Descarga de clientes a Excel con los filtros aplicados.
- Actividad reciente: Consultas al historial de eventos y seguimientos del cliente.

### 4.3. Módulo Helpdesk / Mesa de Ayuda y Gestión de SLA

- Ciclo de Vida del Ticket: `ABIERTO` -> `ASIGNADO` -> `EN_PROCESO` -> `PENDIENTE` -> `RESUELTO` -> `CERRADO`.
- Motor de SLA Automatizado:
  - Al crear un ticket, se consulta la tabla `configuracion_sla` según la prioridad (`BAJA`, `MEDIA`, `ALTA`, `CRITICA`).
  - Se calculan los límites temporales exactos: `sla_respuesta_limite` y `sla_resolucion_limite`.
  - Registro de primera respuesta (`primera_respuesta_cumplida`) y tiempo total de resolución.
- Hilo de Conversación Unificado: Soporte para respuestas públicas y notas internas confidenciales.
- Auditoría Integral: Cada cambio de agente, estado o prioridad genera un registro en `ticket_historial`.
- Encuesta CSAT Automática: Al resolver o cerrar un ticket se puede generar una encuesta de atención.
- Mensajería: Conversación entre soporte y contacto del portal, con notas internas separadas.
- Adjuntos: Subida y consulta de archivos autorizados; validación de extensión y tamaño.
- Notificaciones: Avisos en la interfaz y registro de eventos asociados a tickets.

### 4.4. Módulo de Renovaciones y Retención de Contratos

- Detección Proactiva de Vencimientos: Clasificación por urgencia (<30 días, 31-90 días y >90 días).
- Métricas en Tiempo Real: Conteo de contratos por vencer y monto total de ARR en riesgo.
- Bitácora de Seguimientos: Registro de gestiones comerciales y cambio de estado (`EN_NEGOCIACION`, `RENOVADO`, `NO_RENOVADO`).
- Propuestas: El Administrador envía una fecha y mensaje de renovación al contacto principal.
- Respuesta: El contacto principal puede aceptar, rechazar o proponer una contraoferta desde el portal.
- Confirmación: Se actualiza el contrato, se registra el seguimiento y se recalcula el Health Score.

### 4.5. Motor de Cálculo de Health Score

El servicio `HealthScoreService` calcula un puntaje de 0 a 100 evaluando 4 pilares:

1. Penalización por Tickets Críticos: Descuento por tickets abiertos con prioridad `CRITICA` o `ALTA`.
2. Cumplimiento de SLA: Penalización si existen tickets que superaron el tiempo límite de resolución.
3. Satisfacción del Cliente (CSAT): Calificación promedio de encuestas recibidas.
4. Urgencia de Renovación: Impacto de contratos próximos a expirar sin seguimiento comercial.

Clasificación resultante:

- [80 - 100]: SALUDABLE (Verde)
- [50 - 79]:  OBSERVACIÓN (Amarillo)
- [0 - 49]:   EN RIESGO (Rojo)

### 4.6. Portal del Cliente

- Acceso independiente: Los contactos autorizados utilizan credenciales propias del portal.
- Primer ingreso: Cambio obligatorio de contraseña temporal.
- Mis Tickets: Búsqueda, filtros, indicadores y detalle de incidencias.
- Nueva Incidencia: Registro de tickets con archivos PNG, JPG, JPEG, PDF o TXT (hasta 20 MB por archivo).
- Seguimiento: Mensajes y adjuntos en el ticket. Las notas internas no se muestran al cliente.
- Encuestas: Respuesta CSAT de 1 a 5 puntos con comentario opcional desde notificaciones.
- Renovaciones: El contacto principal puede responder propuestas y enviar contraofertas.
- Mi Cuenta: Consulta del perfil y cambio de contraseña mediante modal.

### 4.7. Gestión de Usuarios, Servicios y Notificaciones

- Agentes: Registro, edición, activación/desactivación y restablecimiento de credenciales.
- Servicios: Administración de servicios y asociación a clientes según permisos.
- Perfil Interno: Actualización de datos, contraseña y configuración o desactivación de 2FA.
- Notificaciones: Campana para consultar avisos pendientes y abrir el elemento relacionado.

---

## 5. 🛠️ STACK TECNOLÓGICO Y DEPENDENCIAS (pom.xml)

### 5.1. Tecnologías Base

- Lenguaje: Java 21 (LTS).
- Framework: Spring Boot 3.3.3.
- Gestor de Construcción: Apache Maven 3.9+.

### 5.2. Dependencias Principales

| Dependencia                                    | Versión | Propósito                                        |
|------------------------------------------------|---------|--------------------------------------------------|
| `spring-boot-starter-web`                      | 3.3.3   | Servidor embebido Tomcat y arquitectura Spring MVC |
| `spring-boot-starter-data-jpa`                 | 3.3.3   | Hibernate ORM 6.5 y persistencia JPA             |
| `spring-boot-starter-thymeleaf`                | 3.3.3   | Motor de plantillas HTML5 para la interfaz web   |
| `thymeleaf-extras-springsecurity6`             | 3.1.2   | Etiquetas de seguridad en vistas Thymeleaf       |
| `spring-boot-starter-security`                 | 3.3.3   | Autenticación, autorización y filtros de sesión  |
| `spring-boot-starter-validation`               | 3.3.3   | Hibernate Validator / Bean Validation (JSR-380)  |
| `mysql-connector-j`                            | 8.3.0   | Driver JDBC para MySQL 8.x                       |
| `h2`                                           | 2.2.x   | Base de datos en memoria para testing            |
| `springdoc-openapi-starter-webmvc-ui`          | 2.6.0   | Generación Swagger UI y especificación OpenAPI 3 |
| `lombok`                                       | 1.18.x  | Reducción de boilerplate (Getters/Setters/Log)   |
| `spring-boot-devtools`                         | 3.3.3   | Recarga en caliente en entorno de desarrollo     |
| `spring-boot-starter-test`                     | 3.3.3   | JUnit 5, Mockito, AssertJ                        |
| `spring-security-test`                         | 6.3.3   | Utilidades de prueba con MockMvc y usuarios simulados |
| `spring-boot-starter-actuator`                 | 3.3.3   | Comprobaciones de salud y monitoreo de la aplicación |
| `allure-jupiter`                               | Config. | Pasos y resultados de pruebas automatizadas         |
| `poi-ooxml`                                    | 5.2.5   | Exportación de reportes a Excel                     |

---

## 6. ⚙️ CONFIGURACIÓN DE BASE DE DATOS Y PERFILES

### 6.1. Perfil MySQL (application-mysql.yml)

- Driver: `com.mysql.cj.jdbc.Driver`
- URL: `jdbc:mysql://${DB_HOST:localhost}:${DB_PORT:3306}/${DB_NAME:serviclient}` (parámetros adicionales en el archivo de configuración).
- Usuario: configurable mediante `DB_USER` o `SPRING_DATASOURCE_USERNAME`.
- Contraseña: configurable mediante `DB_PASSWORD` o `SPRING_DATASOURCE_PASSWORD`.
- Dialecto JPA: `org.hibernate.dialect.MySQLDialect`
- DDL Auto: `update`
- Cookies de sesión: `Secure=true` y `SameSite=Lax` para el perfil MySQL.

### 6.2. Perfil de Pruebas (application-dev.yml)

- Base de datos: H2 en memoria (`jdbc:h2:mem:crm_helpdesk_db`) con modo compatible MySQL.
- DDL Auto: `create-drop`.
- Consola web H2: deshabilitada. La base de datos sigue disponible para las pruebas.

### 6.3. Configuración General (application.yml)

- Perfil activo por defecto: `mysql`, configurable mediante `SPRING_PROFILES_ACTIVE`.
- Puerto de la aplicación: 8080.
- Tamaño máximo de archivo adjunto: 20 MB por archivo y 50 MB por solicitud.

---

## 7. 🚀 GUÍA RÁPIDA DE EJECUCIÓN Y COMANDOS MAVEN

### 7.1. Compilar el proyecto:

```powershell
mvn clean compile -DskipTests
```

### 7.2. Ejecutar la suite de pruebas automatizadas:

```powershell
mvn clean test
```

### 7.3. Levantar la aplicación con MySQL local:

```powershell
mvn "-Dspring-boot.run.profiles=mysql" spring-boot:run
```

### 7.4. Generar el sitio web Javadoc:

```powershell
mvn javadoc:javadoc -DskipTests
```

Ubicación: target/site/apidocs/index.html

### 7.5. Empaquetar Javadoc en archivo JAR o ZIP:

```powershell
mvn javadoc:jar -DskipTests
```

Ubicación: target/crm-helpdesk-1.0.0-javadoc.jar

```powershell
Compress-Archive -Path target\site\apidocs\* -DestinationPath target\javadoc-serviclient-crm.zip -Force
```

### 7.6. Acceso a interfaces en el navegador:

  - Aplicación Web: http://localhost:8080/
  - Swagger UI:     http://localhost:8080/swagger-ui/index.html
  - OpenAPI JSON:   http://localhost:8080/v3/api-docs
  - OpenAPI YAML:   http://localhost:8080/v3/api-docs.yaml

### 7.7. Ejecución con Docker (desde la raíz del proyecto):

```powershell
docker compose up -d --build app
docker compose ps
docker compose logs --tail=100 app
```

NOTA: La base de datos se almacena en un volumen. No usar `docker compose down -v` en el servidor.

### 7.8. Generar Javadoc desde Docker, sin instalar Maven en Windows:

```powershell
docker run --rm -v "${PWD}:/workspace" -w /workspace maven:3.9.9-eclipse-temurin-21-alpine mvn -B javadoc:javadoc
```

Ubicación: target/site/apidocs/index.html

### 7.9. Exportar OpenAPI YAML para documentación:

```powershell
Invoke-WebRequest -Uri "http://localhost:8080/v3/api-docs.yaml" -OutFile "serviclient-openapi.yaml"
```

---

## 8. 🧪 PRUEBAS Y SEGURIDAD

### 8.1. Pruebas Automatizadas

- Unitarias: JUnit 5 y Mockito para validar servicios y reglas de negocio.
- Integración: Spring Boot Test y H2 para comprobar interacción entre componentes.
- Controladores: MockMvc para verificar rutas, estados de respuesta y autorización.
- Postman: Colección de solicitudes HTTP para validar el comportamiento de los controladores.
- Newman: Ejecución y reporte HTML de la colección de Postman.
- Allure Report: Evidencias de ejecución de pruebas automatizadas.
- Casos incluidos: tickets, Health Score, negociación de renovaciones, portal y registro de empresa.

### 8.2. SonarQube

- Análisis estático del código para detectar observaciones de seguridad, confiabilidad y mantenibilidad.
- `SecurityConfig.java`: Eliminación de la excepción CSRF para `/h2-console/**`.
- `application-dev.yml`: Consola web H2 deshabilitada; la base sigue disponible para los tests.
- `ContactoForm.java`: DTO que limita los campos recibidos para crear y editar contactos.
- `ClienteController.java`: Validación con `@Valid` y `BindingResult`, conversión mediante `toContacto()`.
- `AuthController.java`: Uso de `SessionStatus.setComplete()` al completar el registro.
- Comprobación posterior: Análisis sin vulnerabilidades registradas y Quality Gate aprobado.

### 8.3. OWASP ZAP

- Primer análisis: Observaciones de CSP y atributos de las cookies de sesión.
- `SecurityConfig.java`: Aplicación de la cabecera `Content-Security-Policy` en lugar de Report-Only.
- `application-mysql.yml`: Corrección de la ubicación de `secure` y `same-site: lax`.
- Segundo análisis (02/12/2026, política Pen Test): 0 alertas altas, 3 medias, 0 bajas y 9 informativas.
- Observaciones medias: CSP con `unsafe-inline` para scripts y estilos; acceso público a Actuator.
- CSP: Queda como mejora pendiente; requiere revisar scripts y estilos incrustados y repetir pruebas.
- Actuator: Se configuró un puerto interno separado; falta confirmar el resultado tras el despliegue.

---

## 9. 🐳 DESPLIEGUE Y MONITOREO

### 9.1. Infraestructura

- Servidor: VPS Contabo con Ubuntu.
- Administración remota: MobaXterm.
- Contenedores: Docker y Docker Compose.
- Servicios principales: Aplicación Spring Boot, MySQL 8 y Uptime Kuma.
- Acceso web: Nginx como proxy inverso, dominio DuckDNS y conexión HTTPS.

### 9.2. Contenedores y Persistencia

- `crm-helpdesk-app`: Aplicación ServiClient, puerto interno 8080.
- `crm-helpdesk-mysql`: Base de datos en un volumen persistente.
- `crm-helpdesk-uptime-kuma`: Monitoreo de disponibilidad.
- SonarQube y su base PostgreSQL: Servicios opcionales mediante el perfil `sonar`.
- Los archivos adjuntos se guardan en un volumen y los logs en una ruta persistente.

### 9.3. Estado de Salud y Registros

- Spring Boot Actuator: Endpoint `/actuator/health` para comprobación de estado.
- `docker-compose.yml`: Actuator configurado en el puerto 8081 sin publicación de ese puerto al exterior.
- Healthcheck del contenedor: `curl -f http://localhost:8081/actuator/health`.
- Uptime Kuma: Revisión de disponibilidad del servicio; verificar su URL de monitoreo tras los cambios.
- Evidencias de operación: `docker compose ps`, `docker stats` y `docker compose logs`.
- Logs de aplicación y acceso: Archivos para revisar errores, actividad y funcionamiento.

### 9.4. Mantenimiento

- Preventivo: Revisión de contenedores, logs, uso de recursos y actualizaciones controladas.
- Correctivo: Revisión de incidencias, corrección de errores y nuevo despliegue cuando corresponda.
- Tareas programadas: Verificación de alertas y actualización del Health Score mediante servicios programados.
- Verificación después de un despliegue: Iniciar sesión, crear o consultar tickets, revisar el portal y comprobar contenedores saludables.
