package tn.softsys.buanderie.entity;

import jakarta.persistence.*;
import lombok.*;

/** Modèle de lit : composition de linge à respecter à la distribution (ex. Réanimation, Accouchement). */
@Entity
@Table(name = "modeles_lit", uniqueConstraints = @UniqueConstraint(name = "uk_modele_lit_nom", columnNames = "nom"))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ModeleLit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String nom;

    @Column(length = 255)
    private String description;

    @Builder.Default
    @Column(nullable = false)
    private boolean actif = true;
}
