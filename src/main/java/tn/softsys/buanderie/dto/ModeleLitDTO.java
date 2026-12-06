package tn.softsys.buanderie.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.softsys.buanderie.entity.enums.CategLinge;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ModeleLitDTO {

    private Long id;
    private String nom;
    private String description;
    private Boolean actif;
    private Integer nbLits;
    private List<Ligne> lignes;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Ligne {
        private CategLinge categorie;
        private Integer quantite;
        private Boolean obligatoire;
    }
}
