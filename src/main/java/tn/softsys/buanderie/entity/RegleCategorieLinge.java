package tn.softsys.buanderie.entity;

import jakarta.persistence.*;
import lombok.*;
import tn.softsys.buanderie.entity.enums.CategLinge;

/**
 * Règle de reconnaissance de la catégorie d'un linge à partir de sa désignation.
 * Les règles sont examinées par priorité croissante ; la première qui correspond l'emporte.
 */
@Entity
@Table(name = "regles_categorie_linge")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegleCategorieLinge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Mot ou expression recherchée dans la désignation (sans accent, majuscules ou minuscules indifférentes). */
    @Column(name = "mot_cle", nullable = false, length = 100)
    private String motCle;

    /** Second mot qui doit aussi figurer dans la désignation (facultatif). Ex. : CHAMP + TABLE. */
    @Column(name = "mot_cle2", length = 100)
    private String motCle2;

    /** true : la désignation doit COMMENCER par le mot-clé (ex. SIGLE LINGE, mais pas « DRAP AVEC SIGLE »). */
    @Builder.Default
    @Column(name = "debut_seulement", nullable = false)
    private boolean debutSeulement = false;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private CategLinge categorie;

    /** true : l'article n'est pas du linge, il n'est pas importé. */
    @Builder.Default
    @Column(nullable = false)
    private boolean ignorer = false;

    /** Plus petit = examiné en premier. */
    @Builder.Default
    @Column(nullable = false)
    private int priorite = 100;

    @Builder.Default
    @Column(nullable = false)
    private boolean actif = true;
}
