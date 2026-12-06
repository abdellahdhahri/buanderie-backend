package tn.softsys.buanderie.service.management;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.entity.ParametreApplication;
import tn.softsys.buanderie.exception.BusinessException;
import tn.softsys.buanderie.repository.ParametreApplicationRepository;
import tn.softsys.buanderie.service.Reporting.NotificationService;

@Service
@RequiredArgsConstructor
public class FinDeVieService {

    public enum Mode { OFF, NOTIFIER, HORS_SERVICE }

    private static final String CLE_MODE = "FIN_VIE_MODE";
    private static final String CLE_SEUIL = "FIN_VIE_SEUIL_POURCENT";

    private final ParametreApplicationRepository parametres;
    private final NotificationService notificationService;

    @Transactional(readOnly = true)
    public Mode getMode() {
        return parametres.findById(CLE_MODE).map(p -> {
            try {
                return Mode.valueOf(p.getValeur());
            } catch (Exception e) {
                return Mode.NOTIFIER;
            }
        }).orElse(Mode.NOTIFIER);
    }

    @Transactional(readOnly = true)
    public int getSeuilPourcent() {
        return parametres.findById(CLE_SEUIL).map(p -> {
            try {
                return Math.max(1, Integer.parseInt(p.getValeur()));
            } catch (NumberFormatException e) {
                return 100;
            }
        }).orElse(100);
    }

    @Transactional
    public Map<String, Object> enregistrer(String mode, Integer seuilPourcent) {
        if (mode != null) {
            Mode m;
            try {
                m = Mode.valueOf(mode.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new BusinessException("Mode invalide : OFF, NOTIFIER ou HORS_SERVICE.");
            }
            sauver(CLE_MODE, m.name());
        }
        if (seuilPourcent != null) {
            if (seuilPourcent < 1 || seuilPourcent > 100) {
                throw new BusinessException("Le seuil doit être compris entre 1 et 100 (% de la durée de vie).");
            }
            sauver(CLE_SEUIL, String.valueOf(seuilPourcent));
        }
        return lire();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> lire() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("mode", getMode().name());
        r.put("seuilPourcent", getSeuilPourcent());
        return r;
    }

    public boolean estFinDeVie(Linge linge, int nbLavages) {
        Integer dureVie = linge.getDureVie();
        return dureVie != null && dureVie > 0 && (long) nbLavages * 100 >= (long) dureVie * getSeuilPourcent();
    }

    public void notifierSiNecessaire(Linge linge, int nbLavages) {
        if (getMode() != Mode.OFF && estFinDeVie(linge, nbLavages)) {
            notificationService.notifierFinDeVie(linge);
        }
    }

    public boolean doitPasserHorsService(Linge linge) {
        return getMode() == Mode.HORS_SERVICE && estFinDeVie(linge, linge.getNbLavage());
    }

    private void sauver(String cle, String valeur) {
        ParametreApplication p = parametres.findById(cle).orElseGet(ParametreApplication::new);
        p.setCle(cle);
        p.setValeur(valeur);
        parametres.save(p);
    }
}
