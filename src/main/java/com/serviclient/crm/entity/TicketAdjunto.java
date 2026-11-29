package com.serviclient.crm.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.Locale;

@Entity
@Table(name = "ticket_adjuntos")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TicketAdjunto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mensaje_id")
    private TicketMensaje mensaje;

    @Column(name = "nombre_archivo", nullable = false, length = 255)
    private String nombreArchivo;

    @Column(name = "url_archivo", nullable = false, length = 500)
    private String urlArchivo;

    @Column(name = "tipo_archivo", length = 100)
    private String tipoArchivo;

    @Column(name = "tamano")
    private Long tamano;

    @Builder.Default
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }

    /**
     * Formatea el tamaño del archivo en bytes, KB o MB para mostrarlo en la interfaz.
     *
     * @return tamaño legible o {@code "-"} si no está disponible
     */
    @Transient
    public String getTamanoFormateado() {
        if (tamano == null || tamano < 0) {
            return "-";
        }
        if (tamano < 1024) {
            return tamano + " B";
        }
        if (tamano < 1024L * 1024L) {
            return (tamano / 1024) + " KB";
        }
        return String.format(Locale.US, "%.1f MB", tamano / (1024.0 * 1024.0));
    }

    /**
     * Obtiene la extensión del archivo en mayúsculas para mostrarla como etiqueta visual.
     *
     * @return extensión en mayúsculas (ej. {@code PDF}, {@code PNG}) o {@code FILE}
     */
    @Transient
    public String getExtensionMayuscula() {
        if (nombreArchivo == null || nombreArchivo.isBlank()) {
            return "FILE";
        }
        int punto = nombreArchivo.lastIndexOf('.');
        if (punto < 0 || punto == nombreArchivo.length() - 1) {
            return "FILE";
        }
        String ext = nombreArchivo.substring(punto + 1).trim().toUpperCase(Locale.ROOT);
        return ext.length() > 5 ? ext.substring(0, 5) : ext;
    }
}
