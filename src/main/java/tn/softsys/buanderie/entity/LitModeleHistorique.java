package tn.softsys.buanderie.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "lit_modele_historique")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LitModeleHistorique {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "lit_id", nullable = false)
    private Long litId;

    @Column(name = "code_lit", length = 100)
    private String codeLit;

    @Column(name = "ancien_modele_id")
    private Long ancienModeleId;

    @Column(name = "ancien_modele_nom", length = 150)
    private String ancienModeleNom;

    @Column(name = "nouveau_modele_id")
    private Long nouveauModeleId;

    @Column(name = "nouveau_modele_nom", length = 150)
    private String nouveauModeleNom;

    @Column(name = "agent_id")
    private Long agentId;

    @Column(name = "agent_nom", length = 200)
    private String agentNom;

    @Column(length = 500)
    private String motif;

    @Column(nullable = false, length = 20)
    private String origine;

    @Column(name = "date_operation", nullable = false)
    private LocalDateTime dateOperation;

    @PrePersist
    protected void onCreate() {
        if (dateOperation == null) {
            dateOperation = LocalDateTime.now();
        }
    }
}
