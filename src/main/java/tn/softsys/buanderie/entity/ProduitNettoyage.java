package tn.softsys.buanderie.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Produit de nettoyage utilisé au lavage (détergent, désinfectant…). Géré en interne, indépendant de CUBIX. */
@Entity
@Table(name = "produits_nettoyage")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProduitNettoyage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String designation;

    @Column(name = "code_barre", unique = true, length = 100)
    private String codeBarre;

    private Double dosage;

    private Double dilution;

    @Column(name = "volume_total")
    private Double volumeTotal;

    @Column(name = "concentration_active")
    private Double concentrationActive;

    @Column(name = "duree_utilisation_apres_ouverture")
    private Integer dureeUtilisationApresOuverture;

    @Column(name = "temperature_stockage")
    private Double temperatureStockage;


    @Column(name = "type_produit", length = 30)
    private String typeProduit;

    @Column(name = "utilise_pour", length = 60)
    private String utilisePour;

    /** Ce produit est-il autorisé pour ce critère de lavage (INFECTE, BLANC ou COULEUR) ? */
    public boolean autorisePour(String critere) {
        if (utilisePour == null || critere == null) return false;
        for (String c : utilisePour.split(",")) {
            if (c.trim().equalsIgnoreCase(critere)) return true;
        }
        return false;
    }

    @Builder.Default
    @Column(nullable = false)
    private boolean actif = true;
}
