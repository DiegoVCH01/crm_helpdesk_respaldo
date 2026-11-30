package com.serviclient.crm.service;

import com.serviclient.crm.repository.UsuarioRepository;
import com.serviclient.crm.repository.EmpresaRepository;
import com.serviclient.crm.repository.RolRepository;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Epic("ServiClient CRM Helpdesk")
@Feature("Gestión de usuarios y credenciales")
@DisplayName("Pruebas unitarias - UsuarioService")
@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private EmpresaRepository empresaRepository;

    @Mock
    private RolRepository rolRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UsuarioService usuarioService;

    @Test
    @Story("Validación de cambio de contraseña")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("Debe rechazar una contraseña formada solo por espacios")
    @Description("Comprueba que el servicio rechace una contraseña temporal compuesta únicamente por espacios y que no consulte ni modifique el repositorio ni invoque el codificador.")
    void rechazarPasswordSoloEspacios() {

        IllegalArgumentException error = Allure.step(
            "1. Intentar cambiar la contraseña usando únicamente espacios",
            () -> {
                return assertThrows(
                    IllegalArgumentException.class,
                    () -> usuarioService.cambiarPasswordTemporal(
                        1L, "        ", "        ")
                );
            }
        );

        Allure.step(
            "2. Verificar el mensaje de validación",
            () -> assertEquals(
                "La contraseña no puede contener solo espacios.",
                error.getMessage()
            )
        );

        Allure.step(
            "3. Comprobar que no se acceda al repositorio ni al codificador",
            () -> verifyNoInteractions(usuarioRepository, passwordEncoder)
        );

        adjuntar(
            "Resultado de validación de contraseña",
            "text/plain",
            "Usuario ID: 1"
                + "\nContraseña recibida: solo espacios"
                + "\nResultado esperado: rechazo"
                + "\nResultado obtenido: " + error.getClass().getSimpleName()
                + "\nMensaje: " + error.getMessage()
                + "\nAcceso al repositorio: no"
                + "\nUso de PasswordEncoder: no"
        );
    }

  private void adjuntar(String nombre, String tipo, String contenido) {
    Allure.addAttachment(nombre, tipo, contenido, ".txt");
  }

}
