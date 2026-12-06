package tn.softsys.buanderie.entity;

import jakarta.persistence.*;
import lombok.*;
import tn.softsys.buanderie.entity.enums.CategLinge;

/** Une ligne de composition : une catégorie de linge et la quantité exacte attendue sur le lit. */
@Entity
@Table(name = "modeles_lit_lignes")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ModeleLitLigne {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "modele_id", nullable = false)
    private Long modeleId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private CategLinge categorie;

    @Column(nullable = false)
    private int quantite;

    @Builder.Default
    @Column(nullable = false)
    private boolean obligatoire = true;
}
