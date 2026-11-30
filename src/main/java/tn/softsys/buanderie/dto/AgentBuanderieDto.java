package tn.softsys.buanderie.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentBuanderieDto {

    private Long id;
    private String nom;
    private String prenom;
    private String matricule;
    private String codeBarre;
    private Boolean actif;
    private Long serviceAffectationId;
    private String source;
    private List<EtapeHabilitee> etapes;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EtapeHabilitee {
        private Long id;
        private String nom;
        private String code;
        private Integer ordre;
    }
}
