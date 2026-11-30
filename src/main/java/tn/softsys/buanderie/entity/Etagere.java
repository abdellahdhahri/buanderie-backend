package tn.softsys.buanderie.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.*;
import lombok.*;

/** Étagère de stockage temporaire en buanderie : un service peut en avoir plusieurs. */
@Entity
@Table(
        name = "etageres",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_etagere_code_barre", columnNames = {"code_barre"})
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Etagere {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Libellé court visible sur l'étagère (ex. B2). */
    @Column(nullable = false, length = 50)
    private String code;

    @Column(length = 255)
    private String description;

    /** Service propriétaire (null pour une étagère « uniformes »). */
    @Column(name = "service_id")
    private Long serviceId;

    /** Étagère réservée aux uniformes. */
    @Builder.Default
    @Column(nullable = false)
    private Boolean uniformes = false;

    /** Étagère réservée aux linges en panne / hors service (réclamations). */
    @Builder.Default
    @Column(name = "hors_service", nullable = false)
    private Boolean horsService = false;

    /** Nombre maximal de linges (null = illimité). */
    private Integer capacite;

    @Builder.Default
    private Boolean actif = true;

    /** Code-barres généré automatiquement (ETG + 9 caractères). */
    @Column(name = "code_barre", length = 20)
    private String codeBarre;

    @Builder.Default
    private LocalDateTime dateCreation = LocalDateTime.now();

    @PrePersist
    public void prePersist() {
        if (codeBarre == null || codeBarre.isBlank()) {
            codeBarre = "ETG" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase();
        }
    }
}
