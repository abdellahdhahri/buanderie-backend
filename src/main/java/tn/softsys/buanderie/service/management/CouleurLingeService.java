package tn.softsys.buanderie.service.management;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.CouleurLinge;
import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.entity.ParametreApplication;
import tn.softsys.buanderie.entity.enums.ModeTriCouleur;
import tn.softsys.buanderie.exception.BusinessException;
import tn.softsys.buanderie.repository.BacRepository;
import tn.softsys.buanderie.repository.CouleurLingeRepository;
import tn.softsys.buanderie.repository.LingeRepository;
import tn.softsys.buanderie.repository.ParametreApplicationRepository;

/** Palette de couleurs paramétrable, affectation aux linges et réglage du tri par couleur. */
@Service
@RequiredArgsConstructor
public class CouleurLingeService {

    private static final String CLE_MODE_TRI = "TRI_COULEUR_MODE";
    private static final Pattern HEX = Pattern.compile("^#[0-9A-Fa-f]{6}$");

    private final CouleurLingeRepository repository;
    private final ParametreApplicationRepository parametres;
    private final LingeRepository lingeRepository;
    private final BacRepository bacRepository;
    private final tn.softsys.buanderie.repository.FamilleCouleurRepository familleRepository;

    private final Map<Long, CouleurLinge> cache = new ConcurrentHashMap<>();

    // ------------------------------------------------------------------ palette

    @Transactional(readOnly = true)
    public List<CouleurLinge> lister(boolean seulementActives) {
        return seulementActives ? repository.findByActifTrueOrderByOrdreAscNomAsc()
                : repository.findAllByOrderByOrdreAscNomAsc();
    }

    @Transactional
    public CouleurLinge creer(CouleurLinge c) {
        valider(c);
        c.setId(null);
        c.setFamilleId(verifierFamille(c.getFamilleId()));
        c.setCode(normaliserCode(c.getCode() != null && !c.getCode().isBlank() ? c.getCode() : c.getNom()));
        if (repository.findByCodeIgnoreCase(c.getCode()).isPresent()) {
            throw new BusinessException("La couleur « " + c.getCode() + " » existe déjà.");
        }
        cache.clear();
        return repository.save(c);
    }

    @Transactional
    public CouleurLinge modifier(Long id, CouleurLinge d) {
        CouleurLinge c = repository.findById(id).orElseThrow(() -> new BusinessException("Couleur introuvable."));
        valider(d);
        c.setNom(d.getNom().trim());
        c.setHex(d.getHex().toUpperCase(Locale.ROOT));
        c.setFamilleId(verifierFamille(d.getFamilleId()));
        c.setOrdre(d.getOrdre());
        c.setActif(d.isActif());
        cache.clear();
        return repository.save(c);
    }

    /** Une couleur utilisée n'est pas supprimée : il faut la désactiver. */
    @Transactional
    public void supprimer(Long id) {
        CouleurLinge c = repository.findById(id).orElseThrow(() -> new BusinessException("Couleur introuvable."));
        long linges = lingeRepository.countByCouleurId(id);
        long bacs = bacRepository.countByCouleurId(id);
        if (linges > 0 || bacs > 0) {
            throw new BusinessException("La couleur « " + c.getNom() + " » est utilisée (" + linges + " linge(s), "
                    + bacs + " bac(s)) : désactivez-la au lieu de la supprimer.");
        }
        repository.delete(c);
        cache.clear();
    }

    /** Couleur par id (avec cache) ou null. */
    public CouleurLinge parId(Long id) {
        if (id == null) {
            return null;
        }
        return cache.computeIfAbsent(id, i -> repository.findById(i).orElse(null));
    }

    // ------------------------------------------------------------------ affectation

    /** Applique (ou retire, si couleurId est null) une couleur à une sélection de linges. */
    @Transactional
    public Map<String, Object> appliquer(List<Long> ids, Long couleurId) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("Sélectionnez au moins un linge.");
        }
        if (couleurId != null) {
            CouleurLinge c = repository.findById(couleurId)
                    .orElseThrow(() -> new BusinessException("Couleur introuvable."));
            if (!c.isActif()) {
                throw new BusinessException("La couleur « " + c.getNom() + " » est désactivée.");
            }
        }
        List<Linge> linges = lingeRepository.findAllById(ids);
        linges.forEach(l -> l.setCouleurId(couleurId));
        lingeRepository.saveAll(linges);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("couleurId", couleurId);
        r.put("nbLinges", linges.size());
        r.put("introuvables", ids.size() - linges.size());
        return r;
    }

    // ------------------------------------------------------------------ tri

    @Transactional(readOnly = true)
    public ModeTriCouleur getModeTri() {
        return parametres.findById(CLE_MODE_TRI)
                .map(ParametreApplication::getValeur)
                .map(v -> {
                    try {
                        return ModeTriCouleur.valueOf(v);
                    } catch (IllegalArgumentException e) {
                        return ModeTriCouleur.OFF;
                    }
                })
                .orElse(ModeTriCouleur.OFF);
    }

    @Transactional
    public ModeTriCouleur setModeTri(ModeTriCouleur mode) {
        if (mode == null) {
            throw new BusinessException("Mode invalide : OFF, AVERTIR ou STRICT.");
        }
        ParametreApplication p = parametres.findById(CLE_MODE_TRI).orElseGet(ParametreApplication::new);
        p.setCle(CLE_MODE_TRI);
        p.setValeur(mode.name());
        parametres.save(p);
        return mode;
    }

    /**
     * Deux couleurs sont compatibles si elles sont identiques ou de la même famille de tri.
     * Une couleur absente (linge ou bac) est toujours compatible.
     */
    public boolean compatibles(Long couleurBac, Long couleurLinge) {
        if (couleurBac == null || couleurLinge == null || Objects.equals(couleurBac, couleurLinge)) {
            return true;
        }
        CouleurLinge a = parId(couleurBac);
        CouleurLinge b = parId(couleurLinge);
        return a != null && b != null && a.getFamilleId() != null && a.getFamilleId().equals(b.getFamilleId());
    }

    public String nom(Long id) {
        CouleurLinge c = parId(id);
        return c == null ? null : c.getNom();
    }

    // ------------------------------------------------------------------ outils

    /** Palette de départ : crée seulement les couleurs manquantes. */
    @Transactional
    public void initialiserPalette() {
        String[][] base = {
                {"BLANC", "Blanc", "#FFFFFF"}, {"BLEU", "Bleu", "#1E66F5"}, {"ROUGE", "Rouge", "#D20F39"},
                {"VERT", "Vert", "#2E9E4F"}, {"JAUNE", "Jaune", "#F2C200"}, {"ORANGE", "Orange", "#F57C00"},
                {"ROSE", "Rose", "#EC6FA6"}, {"VIOLET", "Violet", "#7C3AED"}, {"GRIS", "Gris", "#8A8F98"},
                {"MARRON", "Marron", "#8B5A2B"}, {"NOIR", "Noir", "#1F1F1F"}
        };
        int ordre = 1;
        for (String[] b : base) {
            if (repository.findByCodeIgnoreCase(b[0]).isEmpty()) {
                repository.save(CouleurLinge.builder().code(b[0]).nom(b[1]).hex(b[2]).ordre(ordre).build());
            }
            ordre++;
        }
    }

    public Map<String, Object> infosCouleur(Long id) {
        Map<String, Object> m = new HashMap<>();
        CouleurLinge c = parId(id);
        m.put("couleurId", id);
        m.put("couleurNom", c == null ? null : c.getNom());
        m.put("couleurHex", c == null ? null : c.getHex());
        return m;
    }


    private void valider(CouleurLinge c) {
        if (c == null || c.getNom() == null || c.getNom().isBlank()) {
            throw new BusinessException("Le nom de la couleur est obligatoire.");
        }
        if (c.getHex() == null || !HEX.matcher(c.getHex().trim()).matches()) {
            throw new BusinessException("La teinte doit être au format #RRGGBB.");
        }
        c.setNom(c.getNom().trim());
        c.setHex(c.getHex().trim().toUpperCase(Locale.ROOT));
    }

    private String normaliserCode(String valeur) {
        return java.text.Normalizer.normalize(valeur, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
    }

    private Long verifierFamille(Long familleId) {
        if (familleId == null) {
            return null;
        }
        var f = familleRepository.findById(familleId)
                .orElseThrow(() -> new BusinessException("Famille introuvable."));
        if (!f.isActif()) {
            throw new BusinessException("La famille « " + f.getNom() + " » est désactivée.");
        }
        return familleId;
    }
}
