package tn.softsys.buanderie.service.management;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.ParametreApplication;
import tn.softsys.buanderie.entity.enums.CritereTri;
import tn.softsys.buanderie.entity.enums.ModeTriCouleur;
import tn.softsys.buanderie.exception.BusinessException;
import tn.softsys.buanderie.repository.ParametreApplicationRepository;

@Service
@RequiredArgsConstructor
public class TriParametreService {

    private static final String CLE_CRITERES = "TRI_CRITERES";
    private static final String CLE_MODE = "TRI_MODE";
    /** Ancien réglage (tri par couleur seul) : lu en repli pour ne rien casser. */
    private static final String CLE_ANCIEN = "TRI_COULEUR_MODE";

    private final ParametreApplicationRepository parametres;

    @Transactional(readOnly = true)
    public Set<CritereTri> getCriteres() {
        var p = parametres.findById(CLE_CRITERES).orElse(null);
        if (p != null) {
            return lire(p.getValeur());
        }
        // repli sur l'ancien réglage « tri par couleur »
        ModeTriCouleur ancien = ancienMode();
        return ancien == ModeTriCouleur.OFF ? EnumSet.noneOf(CritereTri.class) : EnumSet.of(CritereTri.COULEUR);
    }

    /** AVERTIR ou STRICT (STRICT par défaut). */
    @Transactional(readOnly = true)
    public ModeTriCouleur getMode() {
        var p = parametres.findById(CLE_MODE).orElse(null);
        if (p != null) {
            return lireMode(p.getValeur());
        }
        ModeTriCouleur ancien = ancienMode();
        return ancien == ModeTriCouleur.AVERTIR ? ModeTriCouleur.AVERTIR : ModeTriCouleur.STRICT;
    }

    public boolean strict() {
        return getMode() == ModeTriCouleur.STRICT;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> lireParametres() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("criteres", getCriteres().stream().map(Enum::name).toList());
        r.put("mode", getMode().name());
        return r;
    }

    @Transactional
    public Map<String, Object> enregistrer(java.util.List<String> criteres, String mode) {
        Set<CritereTri> set = EnumSet.noneOf(CritereTri.class);
        if (criteres != null) {
            for (String c : criteres) {
                try {
                    set.add(CritereTri.valueOf(c.trim().toUpperCase()));
                } catch (Exception e) {
                    throw new BusinessException("Critère inconnu : " + c + " (CATEGORIE ou COULEUR).");
                }
            }
        }
        ModeTriCouleur m;
        try {
            m = ModeTriCouleur.valueOf(mode == null ? "STRICT" : mode.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Mode invalide : AVERTIR ou STRICT.");
        }
        if (m == ModeTriCouleur.OFF) {
            throw new BusinessException("Pour ne pas contrôler un critère, décochez-le : le mode est AVERTIR ou STRICT.");
        }
        sauver(CLE_CRITERES, set.stream().map(Enum::name).collect(Collectors.joining(",")));
        sauver(CLE_MODE, m.name());
        return lireParametres();
    }

    // ------------------------------------------------------------------ compatibilité avec l'ancien endpoint couleur

    /** Ancien mode « tri par couleur » : OFF si COULEUR n'est pas actif, sinon le mode courant. */
    @Transactional(readOnly = true)
    public ModeTriCouleur modeCouleur() {
        return getCriteres().contains(CritereTri.COULEUR) ? getMode() : ModeTriCouleur.OFF;
    }

    @Transactional
    public ModeTriCouleur definirModeCouleur(ModeTriCouleur mode) {
        if (mode == null) {
            throw new BusinessException("Mode invalide : OFF, AVERTIR ou STRICT.");
        }
        Set<CritereTri> criteres = EnumSet.noneOf(CritereTri.class);
        criteres.addAll(getCriteres());
        if (mode == ModeTriCouleur.OFF) {
            criteres.remove(CritereTri.COULEUR);
            sauver(CLE_CRITERES, criteres.stream().map(Enum::name).collect(Collectors.joining(",")));
            sauver(CLE_MODE, getMode().name());
        } else {
            criteres.add(CritereTri.COULEUR);
            sauver(CLE_CRITERES, criteres.stream().map(Enum::name).collect(Collectors.joining(",")));
            sauver(CLE_MODE, mode.name());
        }
        return modeCouleur();
    }

    // ------------------------------------------------------------------ outils

    private ModeTriCouleur ancienMode() {
        return parametres.findById(CLE_ANCIEN).map(p -> lireMode(p.getValeur())).orElse(ModeTriCouleur.OFF);
    }

    private ModeTriCouleur lireMode(String v) {
        try {
            return ModeTriCouleur.valueOf(v);
        } catch (Exception e) {
            return ModeTriCouleur.STRICT;
        }
    }

    private Set<CritereTri> lire(String v) {
        Set<CritereTri> set = EnumSet.noneOf(CritereTri.class);
        if (v != null && !v.isBlank()) {
            Arrays.stream(v.split(",")).map(String::trim).filter(s -> !s.isEmpty()).forEach(s -> {
                try {
                    set.add(CritereTri.valueOf(s));
                } catch (IllegalArgumentException ignored) {
                }
            });
        }
        return set;
    }

    private void sauver(String cle, String valeur) {
        ParametreApplication p = parametres.findById(cle).orElseGet(ParametreApplication::new);
        p.setCle(cle);
        p.setValeur(valeur);
        parametres.save(p);
    }
}
