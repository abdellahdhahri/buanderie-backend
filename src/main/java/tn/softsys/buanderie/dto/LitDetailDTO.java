package tn.softsys.buanderie.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.softsys.buanderie.entity.Lit;
import tn.softsys.buanderie.service.referentiel.CleReferentiel;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LitDetailDTO {

    private Long id;
    private Long cle;
    private Long chambreId;
    private Long chambreCle;
    private String chambreCode;
    private String code;
    private String reference;
    private String description;
    private String type;
    private Boolean actif;
    private Boolean infecte;
    private Integer etat;
    private String etatLibelle;
    private Boolean occupe;
    private String source;
    private Long modeleLitId;

    public static String libelleEtat(Integer etat) {
        if (etat == null) {
            return null;
        }
        return switch (etat) {
            case 0 -> "Libre";
            case 2 -> "Occupé";
            default -> null;
        };
    }

    public static LitDetailDTO depuis(Lit lit) {
        return LitDetailDTO.builder()
                .id(lit.getId())
                .cle(CleReferentiel.cle(lit))
                .chambreId(lit.getChambre().getId())
                .chambreCle(CleReferentiel.cle(lit.getChambre()))
                .chambreCode(lit.getChambre().getCode())
                .code(lit.getCode())
                .reference(lit.getReference())
                .description(lit.getDescription())
                .type(lit.getType())
                .actif(lit.getActif())
                .infecte(lit.getInfecte())
                .etat(lit.getEtatExterne())
                .etatLibelle(libelleEtat(lit.getEtatExterne()))
                .occupe(lit.getEtatExterne() == null ? null : lit.getEtatExterne() == 2)
                .modeleLitId(lit.getModeleLitId())
                .source(lit.getSource() != null ? lit.getSource().name() : null)
                .build();
    }
}
