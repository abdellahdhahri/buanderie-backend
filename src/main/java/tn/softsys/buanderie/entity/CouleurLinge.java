package tn.softsys.buanderie.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "couleurs_linge", uniqueConstraints = @UniqueConstraint(name = "uk_couleur_code", columnNames = "code"))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CouleurLinge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 60)
    private String nom;

    @Column(nullable = false, length = 7)
    private String hex;


    @Column(name = "famille_id")
    private Long familleId;

    @Builder.Default
    @Column(nullable = false)
    private int ordre = 0;

    @Builder.Default
    @Column(nullable = false)
    private boolean actif = true;
}
