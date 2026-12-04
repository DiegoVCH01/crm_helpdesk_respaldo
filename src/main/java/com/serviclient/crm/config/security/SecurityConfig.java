package com.serviclient.crm.config.security;

import com.serviclient.crm.entity.Usuario;
import com.serviclient.crm.repository.UsuarioRepository;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.security.servlet.PathRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import com.serviclient.crm.repository.CuentaPortalRepository;
import java.util.Collections;

/**
 * Configuración central de seguridad web y control de acceso basada en Spring
 * Security.
 * <p>
 * Define una arquitectura de doble cadena de filtros de seguridad
 * ({@link SecurityFilterChain}):
 * <ol>
 * <li><b>Cadena de Portal de Clientes (Order 1):</b> Protege las rutas
 * {@code /portal/**} y {@code /portalusuario/**},
 * utilizando {@code ClienteUserDetailsService},
 * {@link DaoAuthenticationProvider} específico y
 * el filtro {@link CambioPasswordPortalFilter}.</li>
 * <li><b>Cadena Principal Administrativa (Order 2):</b> Protege la consola de
 * gestión para usuarios internos
 * (ADMIN, AGENTE, SUPERVISOR), control de acceso granular basado en
 * roles/permisos y
 * el filtro {@link CambioPasswordObligatorioFilter}.</li>
 * </ol>
 *
 * @author ServiClient Dev Team
 * @version 1.0.0
 * @see org.springframework.security.web.SecurityFilterChain
 * @see CustomUserDetailsService
 * @see ClienteUserDetailsService
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService;
    private final LoginAccessLogger loginAccessLogger;

    /**
     * Política CSP en modo Report-Only.
     * <p>
     * Se usa {@code Content-Security-Policy-Report-Only} porque la aplicación
     * utiliza estilos inline y scripts inline de forma extensiva en las plantillas
     * Thymeleaf, lo que impide una política restrictiva sin rediseño. Esta política
     * permite monitorear violaciones en DevTools sin romper la aplicación.
     * <p>
     * Para pasar a modo enforced, cambiar el nombre del header a
     * {@code Content-Security-Policy} una vez validadas las violaciones en staging.
     */
    private static final String CSP_REPORT_ONLY_POLICY =
            "default-src 'self'; " +
            "script-src 'self' 'unsafe-inline' cdn.tailwindcss.com cdnjs.cloudflare.com cdn.jsdelivr.net; " +
            "style-src 'self' 'unsafe-inline' cdnjs.cloudflare.com fonts.googleapis.com; " +
            "font-src 'self' cdnjs.cloudflare.com fonts.gstatic.com data:; " +
            "img-src 'self' data:; " +
            "connect-src 'self'; " +
            "form-action 'self'; " +
            "frame-ancestors 'self'; " +
            "object-src 'none'; " +
            "base-uri 'self'";

    /**
     * Bean del codificador de contraseñas utilizando el algoritmo seguro BCrypt.
     *
     * @return instancia de {@link BCryptPasswordEncoder}
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Proveedor de autenticación DAO para usuarios internos y administradores.
     *
     * @return proveedor configurado con {@code CustomUserDetailsService} y BCrypt
     */
    @Bean
    public DaoAuthenticationProvider adminAuthenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    /**
     * Proveedor de autenticación DAO específico para usuarios y contactos del
     * portal de clientes.
     *
     * @param clienteUserDetailsService servicio de detalles de clientes
     * @return proveedor configurado para el portal
     */
    @Bean
    public DaoAuthenticationProvider clienteAuthenticationProvider(
            @Qualifier("clienteUserDetailsService") UserDetailsService clienteUserDetailsService) {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(clienteUserDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    // ==========================================
    // FILTRO 1: PORTAL DE CLIENTES
    // ==========================================
    /**
     * Cadena de filtros de seguridad prioritaria para el Portal de Clientes
     * (autoservicio).
     *
     * @param http                          constructor de seguridad HTTP
     * @param clienteAuthenticationProvider proveedor de autenticación de clientes
     * @param cuentaPortalRepository        repositorio de cuentas del portal
     * @return {@link SecurityFilterChain} configurado para el portal
     * @throws Exception ante fallos de configuración
     */
    @Bean
    @Order(1)
    public SecurityFilterChain portalClienteSecurityFilterChain(
            HttpSecurity http,
            DaoAuthenticationProvider clienteAuthenticationProvider, CuentaPortalRepository cuentaPortalRepository)
            throws Exception {

        ProviderManager authManager = new ProviderManager(Collections.singletonList(clienteAuthenticationProvider));

        http
                .securityMatcher("/portalusuario/**", "/portal/**")
                .authenticationManager(authManager)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/portalusuario/login", "/css/**", "/js/**", "/img/**", "/images/**")
                        .permitAll()
                        .requestMatchers("/portal/**").hasAuthority("ROLE_CLIENTE")
                        .requestMatchers(HttpMethod.POST, "/portalusuario/cambiar-password")
                        .hasAuthority("ROLE_CLIENTE")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/portalusuario/login")
                        .loginProcessingUrl("/portalusuario/login")
                        .usernameParameter("username")
                        .passwordParameter("password")
                        .successHandler((request, response, authentication) -> {
                            loginAccessLogger.logSuccess("PORTAL_CLIENTE", authentication, request);

                            boolean debeCambiar = cuentaPortalRepository
                                    .findByEmail(authentication.getName())
                                    .map(cuenta -> Boolean.TRUE.equals(
                                            cuenta.getRequiereCambioPassword()))
                                    .orElse(true);

                            String destino = debeCambiar
                                    ? "/portalusuario/login"
                                    : "/portal/mis-tickets";

                            response.sendRedirect(request.getContextPath() + destino);
                        })
                        .failureHandler((request, response, exception) -> {
                            loginAccessLogger.logFailure("PORTAL_CLIENTE", request.getParameter("username"), exception,
                                    request);
                            response.sendRedirect(request.getContextPath() + "/portalusuario/login?error=true");
                        })
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/portalusuario/logout")
                        .logoutSuccessUrl("/portalusuario/login?logout=true")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID")
                        .permitAll())
                .headers(headers -> {
                    headers.httpStrictTransportSecurity(hsts -> hsts
                            .maxAgeInSeconds(31536000)
                            .includeSubDomains(false)
                    );
                    headers.addHeaderWriter(new StaticHeadersWriter(
                            "Content-Security-Policy", CSP_REPORT_ONLY_POLICY
                    ));
                });

        http.addFilterAfter(
                new CambioPasswordPortalFilter(cuentaPortalRepository),
                UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    // ==========================================
    // FILTRO 2: PORTAL ADMINISTRADOR (ORIGINAL)
    // ==========================================
    /**
     * Cadena de filtros de seguridad principal para el CRM y consola
     * administrativa.
     *
     * @param http              constructor de seguridad HTTP
     * @param usuarioRepository repositorio de usuarios para el filtro de cambio
     *                          obligatorio de clave
     * @return {@link SecurityFilterChain} configurado para el CRM administrativo
     * @throws Exception ante fallos de configuración
     */
    @Bean
    @Order(2)
    public SecurityFilterChain filterChain(HttpSecurity http, UsuarioRepository usuarioRepository) throws Exception {
        http.authenticationManager(
                new ProviderManager(
                        Collections.singletonList(adminAuthenticationProvider())));
        http.headers(headers -> {
                    headers.frameOptions(frameOptions -> frameOptions.sameOrigin());
                    headers.httpStrictTransportSecurity(hsts -> hsts
                            .maxAgeInSeconds(31536000)
                            .includeSubDomains(false)
                    );
                    headers.addHeaderWriter(new StaticHeadersWriter(
                            "Content-Security-Policy", CSP_REPORT_ONLY_POLICY
                    ));
                })
                .authorizeHttpRequests(
                        auth -> auth.requestMatchers(PathRequest.toStaticResources().atCommonLocations())
                                .permitAll()
                                .requestMatchers(
                                        "/css/**", "/js/**", "/img/**", "/images/**", "/webjars/**", "/favicon.ico")
                                .permitAll()
                                .requestMatchers("/login", "/registro/**", "/olvide-password", "/restablecer-password", "/2fa/**", "/actuator/health")
                                .permitAll()
                                .requestMatchers("/portalusuario/**")
                                .permitAll()
                                // Swagger / OpenAPI
                                .requestMatchers(
                                        "/swagger-ui.html",
                                        "/swagger-ui/**",
                                        "/v3/api-docs",
                                        "/v3/api-docs/**",
                                        "/v3/api-docs.yaml")
                                .permitAll()

                                // CONTROL DE ACCESO POR ROLES
                                .requestMatchers("/clientes/*/contactos/**")
                                .hasRole("ADMIN")

                                .requestMatchers(HttpMethod.GET, "/clientes/exportar")
                                .hasAnyRole("ADMIN", "SUPERVISOR")

                                .requestMatchers("/clientes/nuevo")
                                .hasRole("ADMIN")

                                .requestMatchers(HttpMethod.POST, "/clientes")
                                .hasRole("ADMIN")

                                .requestMatchers("/clientes/*/editar")
                                .hasRole("ADMIN")

                                .requestMatchers("/clientes/*/eliminar")
                                .hasRole("ADMIN")

                                .requestMatchers(HttpMethod.GET, "/clientes", "/clientes/*")
                                .hasAnyRole("ADMIN", "AGENTE", "SUPERVISOR")

                                .requestMatchers("/clientes/**")
                                .hasRole("ADMIN")

                                .requestMatchers("/tickets/**")
                                .hasAnyRole("ADMIN", "AGENTE")

                                .requestMatchers("/agentes/**")
                                .hasRole("ADMIN")
                                .requestMatchers("/servicios", "/servicios/**")
                                .hasRole("ADMIN")
                                .anyRequest()
                                .authenticated())
                .formLogin(
                        form -> {
                            SavedRequestAwareAuthenticationSuccessHandler adminSuccessHandler =
                                    new SavedRequestAwareAuthenticationSuccessHandler();
                            adminSuccessHandler.setDefaultTargetUrl("/dashboard");
                            adminSuccessHandler.setAlwaysUseDefaultTargetUrl(true);

                            form.loginPage("/login")
                                    .loginProcessingUrl("/login")
                                    .usernameParameter("email")
                                    .passwordParameter("password")
                                    .successHandler((request, response, authentication) -> {
                                        CustomUserDetails principal = (CustomUserDetails) authentication.getPrincipal();
                                        Usuario usuario = usuarioRepository.findById(principal.getId()).orElse(null);

                                        if (usuario != null && Boolean.TRUE.equals(usuario.getDebeCambiarPassword())) {
                                            loginAccessLogger.logSuccess("ADMIN", authentication, request);
                                            adminSuccessHandler.onAuthenticationSuccess(request, response, authentication);
                                            return;
                                        }

                                        HttpSession session = request.getSession(true);
                                        session.setAttribute(TwoFactorConstants.PENDING_2FA_AUTH, authentication);
                                        session.removeAttribute(TwoFactorConstants.PENDING_2FA_SETUP_SECRET);

                                        SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();
                                        logoutHandler.setInvalidateHttpSession(false);
                                        logoutHandler.logout(request, response, authentication);

                                        boolean totpConfigurado = usuario != null
                                                && Boolean.TRUE.equals(usuario.getTotpEnabled())
                                                && usuario.getTotpSecret() != null
                                                && !usuario.getTotpSecret().isBlank();

                                        String destino2fa = totpConfigurado ? "/2fa/verificar" : "/2fa/configurar";
                                        response.sendRedirect(request.getContextPath() + destino2fa);
                                    })
                                    .failureHandler((request, response, exception) -> {
                                        loginAccessLogger.logFailure("ADMIN", request.getParameter("email"), exception,
                                                request);
                                        response.sendRedirect(request.getContextPath() + "/login?error=true");
                                    })
                                    .permitAll();
                        })
                .logout(
                        logout -> logout
                                .logoutUrl("/logout")
                                .logoutSuccessUrl("/login?logout=true")
                                .invalidateHttpSession(true)
                                .deleteCookies("JSESSIONID")
                                .permitAll());

        http.addFilterAfter(
                new CambioPasswordObligatorioFilter(usuarioRepository),
                UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}