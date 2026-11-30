package tn.softsys.buanderie.dto.Linge;

import java.util.List;

import lombok.Data;

/** Initialisation d'un ou plusieurs linges après import : état, emplacement (STOCKE) ou lit/chambre (LIVRE). */
@Data
public class InitialisationLingesRequest {

    /** Badge de l'agent qui initialise (obligatoire : sert à l'historique). */
    private String matriculeAgent;

    /** true = simulation : rien n'est enregistré, la réponse indique ce qui serait fait. */
    private boolean simulation;

    private List<Element> linges;

    @Data
    public static class Element {
        private Long lingeId;
        /** Alternative à lingeId. */
        private String codeBarre;
        private String etat;
        /** Pour STOCKE : emplacement de l'arsenal. */
        private Long arsenalEmplacementID;
        /** Pour LIVRE : lit et/ou chambre (la chambre se déduit du lit). */
        private Long litId;
        private Long chambreId;
    }
}
