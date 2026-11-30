package com.serviclient.crm.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.serviclient.crm.dto.RegistroEmpresaDto;
import com.serviclient.crm.service.IEmpresaService;
import com.serviclient.crm.service.IUsuarioService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.support.SimpleSessionStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

@ExtendWith(MockitoExtension.class)
class AuthControllerSessionTest {

  @Mock private IEmpresaService empresaService;
  @Mock private IUsuarioService usuarioService;
  @InjectMocks private AuthController authController;

  @Test
  void registroCorrectoCompletaEstadoDeSesion() {
    RegistroEmpresaDto form = new RegistroEmpresaDto();
    SimpleSessionStatus sessionStatus = new SimpleSessionStatus();

    String vista = authController.procesarPaso3(
        form,
        new BeanPropertyBindingResult(form, "registroForm"),
        new ExtendedModelMap(),
        sessionStatus,
        new RedirectAttributesModelMap());

    assertEquals("redirect:/login", vista);
    assertTrue(sessionStatus.isComplete(), "Debe cerrar el wizard solo después del éxito");
    verify(empresaService).registrarEmpresaCompleta(form);
  }

  @Test
  void registroFallidoConservaEstadoDeSesionParaCorregirDatos() {
    RegistroEmpresaDto form = new RegistroEmpresaDto();
    SimpleSessionStatus sessionStatus = new SimpleSessionStatus();
    when(empresaService.registrarEmpresaCompleta(form))
        .thenThrow(new IllegalArgumentException("Datos de registro inválidos"));

    String vista = authController.procesarPaso3(
        form,
        new BeanPropertyBindingResult(form, "registroForm"),
        new ExtendedModelMap(),
        sessionStatus,
        new RedirectAttributesModelMap());

    assertEquals("auth/registro-paso3", vista);
    assertFalse(sessionStatus.isComplete(), "El wizard debe mantenerse si ocurre un error");
  }
}
