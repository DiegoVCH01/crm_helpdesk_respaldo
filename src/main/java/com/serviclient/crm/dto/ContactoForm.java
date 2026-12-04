package com.serviclient.crm.dto;

import com.serviclient.crm.entity.Contacto;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Datos autorizados desde los formularios de contacto.
 * No permite asignar ID, cliente, estado ni principal desde la petición HTTP.
 */
@Getter
@Setter
public class ContactoForm {

  @NotBlank(message = "El nombre del contacto es obligatorio")
  @Size(max = 100, message = "El nombre no puede superar 100 caracteres")
  private String nombre;

  @Size(max = 100, message = "El apellido no puede superar 100 caracteres")
  private String apellido;

  @Size(max = 120, message = "El cargo no puede superar 120 caracteres")
  private String cargo;

  @NotBlank(message = "El correo del contacto es obligatorio")
  @Email(message = "El correo del contacto no es válido")
  @Size(max = 180, message = "El correo no puede superar 180 caracteres")
  private String email;

  @Size(max = 30, message = "El teléfono no puede superar 30 caracteres")
  private String telefono;

  /** Construye una entidad nueva copiando exclusivamente los cinco campos permitidos. */
  public Contacto toContacto() {
    return Contacto.builder()
        .nombre(nombre.trim())
        .apellido(apellido == null ? null : apellido.trim())
        .cargo(cargo == null ? null : cargo.trim())
        .email(email.trim())
        .telefono(telefono == null ? null : telefono.trim())
        .build();
  }
}
