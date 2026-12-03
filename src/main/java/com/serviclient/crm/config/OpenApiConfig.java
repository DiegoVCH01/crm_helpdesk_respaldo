package com.serviclient.crm.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuración de OpenAPI 3.0 para ServiClient CRM Helpdesk.
 *
 * <p>Swagger UI: /swagger-ui/index.html</p>
 * <p>Especificación JSON: /v3/api-docs</p>
 * <p>Especificación YAML: /v3/api-docs.yaml</p>
 *
 * <p>La aplicación utiliza sesiones de Spring Security y protección CSRF para
 * las solicitudes que modifican información. La autenticación interna incluye 2FA.</p>
 */
@Configuration
public class OpenApiConfig {

    @Value("${server.port:8080}")
    private int serverPort;

    /** Configura los metadatos, servidores, esquemas de seguridad y categorías. */
    @Bean
    public OpenAPI serviclientOpenAPI() {
        return new OpenAPI()
                .info(apiInfo())
                .externalDocs(externalDocs())
                .servers(List.of(
                        new Server()
                                .url("http://localhost:" + serverPort)
                                .description("Desarrollo local"),
                        new Server()
                                .url("https://crm-helpdesk.duckdns.org")
                                .description("Servidor desplegado de ServiClient")
                ))
                .components(new Components()
                        .addSecuritySchemes("session-cookie", sessionCookieScheme())
                        .addSecuritySchemes("csrf-token", csrfScheme())
                )
                .addSecurityItem(new SecurityRequirement().addList("session-cookie"))
                .tags(List.of(
                        new Tag().name("Autenticación")
                                .description("Acceso, registro de empresas en tres pasos, "
                                        + "recuperación de contraseña y autenticación en dos factores (2FA)"),
                        new Tag().name("Dashboard")
                                .description("Indicadores de clientes, tickets, SLA, CSAT y renovaciones"),
                        new Tag().name("Clientes")
                                .description("Gestión de clientes, contactos, Cliente 360°, "
                                        + "Health Score y exportación a Excel"),
                        new Tag().name("Mesa de Ayuda (Tickets)")
                                .description("Registro, asignación, seguimiento, mensajes, "
                                        + "notas internas, adjuntos y control de SLA"),
                        new Tag().name("Renovaciones")
                                .description("Vencimientos, seguimientos, propuestas, "
                                        + "contraofertas y respuesta del cliente"),
                        new Tag().name("Agentes")
                                .description("Administración de agentes, estados y credenciales"),
                        new Tag().name("Portal de Clientes")
                                .description("Acceso del contacto, tickets, mensajes, "
                                        + "encuestas CSAT y respuestas a renovaciones"),
                        new Tag().name("Perfil de Usuario")
                                .description("Actualización de datos, cambio de contraseña "
                                        + "y configuración de 2FA")
                ));
    }

    /** Información principal presentada en Swagger UI y en el archivo OpenAPI. */
    private Info apiInfo() {
        return new Info()
                .title("ServiClient CRM Helpdesk API")
                .description("""
                        **ServiClient** es una aplicación web de gestión de clientes y mesa de ayuda
                        orientada a empresas de servicios B2B. Integra administración de clientes,
                        soporte con SLA, renovaciones, encuestas CSAT y seguimiento de Health Score.

                        ### Módulos y rutas principales
                        | Módulo                      | Ruta principal           |
                        |-----------------------------|--------------------------|
                        | Autenticación y registro    | `/login`, `/registro/**` |
                        | Recuperación de contraseña  | `/olvide-password`       |
                        | Verificación 2FA            | `/2fa/**`                |
                        | Dashboard                   | `/dashboard`             |
                        | Clientes y Cliente 360°     | `/clientes/**`           |
                        | Servicios                   | `/servicios/**`          |
                        | Mesa de ayuda / Tickets     | `/tickets/**`            |
                        | Renovaciones                | `/renovaciones/**`       |
                        | Agentes                     | `/agentes/**`            |
                        | Perfil de usuario           | `/perfil/**`             |
                        | Inicio de sesión del portal | `/portalusuario/login`   |
                        | Portal del Cliente          | `/portal/mis-tickets`    |
                        | Nueva incidencia            | `/portal/tickets/nuevo`  |

                        ### Funcionalidades recientes
                        - **Acceso interno:** autenticación en dos pasos (2FA) y recuperación de contraseña.
                        - **Clientes:** vista 360°, contactos, Health Score y exportación a Excel.
                        - **Tickets:** mensajes, notas internas, adjuntos, seguimiento y SLA.
                        - **Renovaciones:** propuestas y contraofertas de contratos.
                        - **Portal del Cliente:** encuestas CSAT, respuestas a renovaciones,
                          consulta de tickets y cambio de contraseña.

                        ### Rutas adicionales del portal
                        - Encuestas CSAT: `/portal/mis-tickets/encuestas/responder`
                        - Respuestas a renovaciones: `/portal/mis-tickets/renovaciones/{id}/responder`
                        - Contraseña del portal: `/portal/cambiar-password-modal`

                        ### Autenticación y permisos
                        ServiClient utiliza **sesiones HTTP** de Spring Security mediante la cookie
                        `JSESSIONID`. Los usuarios internos inician sesión en `/login` y completan
                        la verificación en dos pasos (2FA) cuando corresponda. Los contactos
                        externos utilizan el acceso separado del Portal del Cliente.

                        Los endpoints protegidos exigen una sesión válida y los permisos del rol
                        correspondiente. Las solicitudes que modifican datos están sujetas a
                        protección CSRF; para probarlas desde Swagger se requiere un token válido.

                        **Nota:** Swagger documenta rutas de Spring MVC, incluidas páginas HTML y
                        acciones de formulario. No todos los endpoints devuelven JSON y algunos
                        redirigen a otras páginas. La disponibilidad de una ruta en la documentación
                        no implica permiso para ejecutarla.
                        """)
                // Se conserva la versión declarada por el proyecto; actualizarla
                // cuando el equipo establezca una nueva versión de publicación.
                .version("1.0.0")
                .contact(new Contact()
                        .name("Equipo de desarrollo ServiClient")
                        .url("https://github.com/dancaldas12/crm_helpdesk"))
                .license(new License()
                        .name("Uso académico / MIT")
                        .url("https://opensource.org/licenses/MIT"));
    }

    /** Repositorio actualizado del proyecto. */
    private ExternalDocumentation externalDocs() {
        return new ExternalDocumentation()
                .description("Repositorio y documentación del proyecto en GitHub")
                .url("https://github.com/dancaldas12/crm_helpdesk");
    }

    /** Autenticación basada en la cookie de sesión de Spring Security. */
    private SecurityScheme sessionCookieScheme() {
        return new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(SecurityScheme.In.COOKIE)
                .name("JSESSIONID")
                .description("Cookie de sesión HTTP de Spring Security. "
                        + "Para las rutas internas se requiere completar el inicio de sesión "
                        + "y la verificación 2FA cuando corresponda. "
                        + "El navegador gestiona la cookie de sesión.");
    }

    /** Token CSRF requerido por Spring Security para operaciones mutantes. */
    private SecurityScheme csrfScheme() {
        return new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(SecurityScheme.In.HEADER)
                .name("X-CSRF-TOKEN")
                .description("Token CSRF utilizado para solicitudes que modifican información "
                        + "(por ejemplo, POST, PUT y DELETE). Debe obtenerse de una sesión "
                        + "válida; en los formularios Thymeleaf aparece como `_csrf`.");
    }
}
