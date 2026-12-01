package tn.softsys.buanderie.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "familles_couleur", uniqueConstraints = @UniqueConstraint(name = "uk_famille_couleur_nom", columnNames = "nom"))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FamilleCouleur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String nom;

    @Builder.Default
    @Column(nullable = false)
    private boolean actif = true;
}
