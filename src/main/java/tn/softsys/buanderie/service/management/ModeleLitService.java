package tn.softsys.buanderie.service.management;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.dto.LitDto;
import tn.softsys.buanderie.dto.ModeleLitDTO;
import tn.softsys.buanderie.entity.Chambre;
import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.entity.Lit;
import tn.softsys.buanderie.entity.ModeleLit;
import tn.softsys.buanderie.entity.ModeleLitLigne;
import tn.softsys.buanderie.entity.enums.CategLinge;
import tn.softsys.buanderie.entity.enums.EtatLinge;
import tn.softsys.buanderie.exception.BusinessException;
import tn.softsys.buanderie.repository.ChambreRepository;
import tn.softsys.buanderie.repository.LingeRepository;
import tn.softsys.buanderie.repository.LitRepository;
import tn.softsys.buanderie.repository.ModeleLitLigneRepository;
import tn.softsys.buanderie.repository.ModeleLitRepository;
import tn.softsys.buanderie.service.referentiel.ChambreLitReferentielService;

/** Modèles de lit (composition de linge) : paramétrage, affectation aux lits et contrôle à la distribution. */
@Service
@RequiredArgsConstructor
public class ModeleLitService {

    private final ModeleLitRepository modeleRepository;
    private final ModeleLitLigneRepository ligneRepository;
    private final LitRepository litRepository;
    private final ChambreRepository chambreRepository;
    private final LingeRepository lingeRepository;
    private final ChambreLitReferentielService chambreLitService;
    private final tn.softsys.buanderie.repository.ParametreApplicationRepository parametres;

    private static final String CLE_MODE = "MODELE_LIT_MODE";
    private static final String CLE_DELAI = "MODELE_LIT_DELAI_MIN";
    private static final String CLE_SUPPLEMENTS = "MODELE_LIT_SUPPLEMENTS";
    private final java.util.Map<Long, java.time.LocalDateTime> litsVusIncomplets =
            new java.util.concurrent.ConcurrentHashMap<>();
    private final tn.softsys.buanderie.repository.HistoriqueLingeRepository historiqueRepository;
    private final tn.softsys.buanderie.service.Reporting.NotificationService notificationService;
    private final java.util.Set<Long> litsDejaSignales = java.util.concurrent.ConcurrentHashMap.newKeySet();

    // ------------------------------------------------------------------ paramétrage

    @Transactional(readOnly = true)
    public List<ModeleLitDTO> lister(boolean seulementActifs) {
        List<ModeleLit> modeles = seulementActifs
                ? modeleRepository.findByActifTrueOrderByNomAsc() : modeleRepository.findAllByOrderByNomAsc();
        return modeles.stream().map(this::versDto).toList();
    }

    @Transactional(readOnly = true)
    public ModeleLitDTO trouver(Long id) {
        return versDto(charger(id));
    }

    @Transactional
    public ModeleLitDTO creer(ModeleLitDTO d) {
        String nom = nomValide(d);
        if (modeleRepository.findByNomIgnoreCase(nom).isPresent()) {
            throw new BusinessException("Le modèle « " + nom + " » existe déjà.");
        }
        ModeleLit m = modeleRepository.save(ModeleLit.builder()
                .nom(nom).description(d.getDescription())
                .actif(d.getActif() == null || d.getActif()).build());
        enregistrerLignes(m.getId(), d.getLignes());
        return versDto(m);
    }

    @Transactional
    public ModeleLitDTO modifier(Long id, ModeleLitDTO d) {
        ModeleLit m = charger(id);
        String nom = nomValide(d);
        modeleRepository.findByNomIgnoreCase(nom).filter(x -> !x.getId().equals(id)).ifPresent(x -> {
            throw new BusinessException("Le modèle « " + nom + " » existe déjà.");
        });
        m.setNom(nom);
        m.setDescription(d.getDescription());
        if (d.getActif() != null) {
            m.setActif(d.getActif());
        }
        modeleRepository.save(m);
        if (d.getLignes() != null) {
            ligneRepository.deleteByModeleId(id);
            enregistrerLignes(id, d.getLignes());
        }
        return versDto(m);
    }

    @Transactional
    public void supprimer(Long id) {
        ModeleLit m = charger(id);
        long n = litRepository.countByModeleLitId(id);
        if (n > 0) {
            throw new BusinessException("Le modèle « " + m.getNom() + " » est affecté à " + n
                    + " lit(s) : désactivez-le ou retirez-le des lits.");
        }
        ligneRepository.deleteByModeleId(id);
        modeleRepository.delete(m);
    }

    // ------------------------------------------------------------------ affectation

    /** Affecte (ou retire, si modeleId est null) un modèle à des lits et/ou à toutes les lits de chambres. */
    @Transactional
    public Map<String, Object> affecter(List<Long> litIds, List<Long> chambreIds, Long modeleId) {
        if (modeleId != null) {
            ModeleLit m = charger(modeleId);
            if (!m.isActif()) {
                throw new BusinessException("Le modèle « " + m.getNom() + " » est désactivé.");
            }
        }
        Map<Long, Lit> lits = new LinkedHashMap<>();
        if (litIds != null) {
            litRepository.findAllById(litIds).forEach(l -> lits.put(l.getId(), l));
        }
        if (chambreIds != null) {
            for (Long chambreId : chambreIds) {
                litRepository.findByChambreId(chambreId).forEach(l -> lits.put(l.getId(), l));
            }
        }
        if (lits.isEmpty()) {
            throw new BusinessException("Sélectionnez au moins un lit ou une chambre.");
        }
        lits.values().forEach(l -> l.setModeleLitId(modeleId));
        litRepository.saveAll(lits.values());

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("modeleId", modeleId);
        r.put("nbLits", lits.size());
        return r;
    }

    // ------------------------------------------------------------------ distribution

    /** Composition du lit : ce qui est attendu, posé et manquant (null si le lit n'a pas de modèle). */
    @Transactional(readOnly = true)
    public Map<String, Object> composition(Long litCle, Long modeleId) {
        if (modeleId == null) {
            return null;
        }
        ModeleLit m = modeleRepository.findById(modeleId).orElse(null);
        if (m == null) {
            return null;
        }
        Map<CategLinge, Integer> poses = compterPoses(litCle);
        List<Map<String, Object>> lignes = new ArrayList<>();
        boolean complet = true;
        for (ModeleLitLigne l : ligneRepository.findByModeleIdOrderByCategorieAsc(modeleId)) {
            int pose = poses.getOrDefault(l.getCategorie(), 0);
            int manque = Math.max(0, l.getQuantite() - pose);
            complet &= !l.isObligatoire() || manque == 0;
            Map<String, Object> ligne = new LinkedHashMap<>();
            ligne.put("categorie", l.getCategorie().name());
            ligne.put("quantite", l.getQuantite());
            ligne.put("pose", pose);
            ligne.put("manque", manque);
            ligne.put("supplement", Math.max(0, pose - l.getQuantite()));
            ligne.put("obligatoire", l.isObligatoire());
            lignes.add(ligne);
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("modeleId", m.getId());
        r.put("modeleNom", m.getNom());
        r.put("composition", lignes);
        r.put("complet", complet);
        // linges posés en plus, hors des catégories du modèle
        java.util.Set<CategLinge> duModele = new java.util.HashSet<>();
        ligneRepository.findByModeleIdOrderByCategorieAsc(modeleId).forEach(l -> duModele.add(l.getCategorie()));
        List<Map<String, Object>> autres = new ArrayList<>();
        poses.forEach((cat, nb) -> {
            if (!duModele.contains(cat)) {
                autres.add(Map.of("categorie", cat.name(), "pose", nb));
            }
        });
        r.put("supplementsAutres", autres);
        r.put("supplementsAutorises", supplementsAutorises());
        return r;
    }

    /**
     * Refuse le linge si le lit a un modèle et que la catégorie n'y figure pas ou que sa quantité est atteinte.
     * Un lit sans modèle n'a aucune restriction.
     */
    @Transactional(readOnly = true)
    public void verifier(Long litCle, Linge linge) {
        if (litCle == null || linge == null) {
            return;
        }
        LitDto lit = chambreLitService.getLitById(litCle);
        if (lit == null || lit.getModeleLitId() == null) {
            return;
        }
        ModeleLit m = modeleRepository.findById(lit.getModeleLitId()).orElse(null);
        if (m == null) {
            return;
        }
        if (supplementsAutorises()) {
            return;   // le modèle est un minimum : des linges en plus sont permis
        }
        List<ModeleLitLigne> lignes = ligneRepository.findByModeleIdOrderByCategorieAsc(m.getId());
        String attendu = resume(lignes);

        ModeleLitLigne ligne = lignes.stream()
                .filter(l -> l.getCategorie() == linge.getCategorie()).findFirst().orElse(null);
        if (ligne == null) {
            throw new BusinessException("Ce lit suit le modèle « " + m.getNom() + " » (" + attendu + ") : "
                    + linge.getCategorie() + " n'en fait pas partie.");
        }
        int pose = compterPoses(litCle).getOrDefault(linge.getCategorie(), 0);
        if (pose >= ligne.getQuantite()) {
            throw new BusinessException("Ce lit suit le modèle « " + m.getNom() + " » (" + attendu + ") : "
                    + linge.getCategorie() + " déjà posé (" + pose + "/" + ligne.getQuantite() + ").");
        }
    }

    // ------------------------------------------------------------------ fin de distribution

    /** Linges en plus du modèle autorisés (quantité supérieure ou autres catégories) ? Oui par défaut. */
    @Transactional(readOnly = true)
    public boolean supplementsAutorises() {
        return parametres.findById(CLE_SUPPLEMENTS).map(p -> !"false".equalsIgnoreCase(p.getValeur())).orElse(true);
    }

    @Transactional
    public boolean setSupplementsAutorises(boolean autorise) {
        var p = parametres.findById(CLE_SUPPLEMENTS).orElseGet(tn.softsys.buanderie.entity.ParametreApplication::new);
        p.setCle(CLE_SUPPLEMENTS);
        p.setValeur(String.valueOf(autorise));
        parametres.save(p);
        return autorise;
    }

    /** AVERTIR ou STRICT (STRICT par défaut) : sévérité du contrôle des lignes obligatoires. */
    @Transactional(readOnly = true)
    public String getMode() {
        return parametres.findById(CLE_MODE).map(p -> "AVERTIR".equals(p.getValeur()) ? "AVERTIR" : "STRICT")
                .orElse("STRICT");
    }

    @Transactional
    public String setMode(String mode) {
        String m = mode == null ? "" : mode.trim().toUpperCase();
        if (!m.equals("AVERTIR") && !m.equals("STRICT")) {
            throw new BusinessException("Mode invalide : AVERTIR ou STRICT.");
        }
        var p = parametres.findById(CLE_MODE).orElseGet(tn.softsys.buanderie.entity.ParametreApplication::new);
        p.setCle(CLE_MODE);
        p.setValeur(m);
        parametres.save(p);
        return m;
    }

    /** Délai (minutes) avant de signaler un lit occupé incomplet ; 0 = immédiat (défaut). */
    @Transactional(readOnly = true)
    public int getDelaiMinutes() {
        return parametres.findById(CLE_DELAI).map(p -> {
            try {
                return Math.max(0, Integer.parseInt(p.getValeur()));
            } catch (NumberFormatException e) {
                return 0;
            }
        }).orElse(0);
    }

    @Transactional
    public int setDelaiMinutes(Integer minutes) {
        if (minutes == null || minutes < 0) {
            throw new BusinessException("Le délai doit être un nombre de minutes supérieur ou égal à 0 (0 = immédiat).");
        }
        var p = parametres.findById(CLE_DELAI).orElseGet(tn.softsys.buanderie.entity.ParametreApplication::new);
        p.setCle(CLE_DELAI);
        p.setValeur(String.valueOf(minutes));
        parametres.save(p);
        return minutes;
    }

    /**
     * Lits qui suivent un modèle, dont la distribution est commencée (au moins un linge posé) mais pas complète
     * (une ligne obligatoire manque). Filtrables par chambre.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> litsIncomplets(Long chambreId) {
        return litsIncomplets(chambreId, false);
    }

    /**
     * @param occupesSeulement true : seulement les lits occupés (état 2) ; un lit sans état connu est considéré
     *                         occupé s'il a au moins un linge posé.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> litsIncomplets(Long chambreId, boolean occupesSeulement) {
        List<Map<String, Object>> resultat = new ArrayList<>();
        for (Lit lit : litRepository.findByModeleLitIdIsNotNull()) {
            Long cle = tn.softsys.buanderie.service.referentiel.CleReferentiel.cle(lit);
            Long chambreCle = lit.getChambre() == null ? null
                    : tn.softsys.buanderie.service.referentiel.CleReferentiel.cle(lit.getChambre());
            if (chambreId != null && !chambreId.equals(chambreCle)) {
                continue;
            }
            List<Linge> poses = lingeRepository.findByLitIdInAndEtat(List.of(cle), EtatLinge.LIVRE);
            boolean occupe = lit.getEtatExterne() != null ? lit.getEtatExterne() == 2 : !poses.isEmpty();
            if (occupesSeulement ? !occupe : (!occupe && poses.isEmpty())) {
                continue;   // lit libre sans distribution commencée
            }
            Map<String, Object> compo = composition(cle, lit.getModeleLitId());
            if (compo == null) {
                continue;
            }
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> lignes = (List<Map<String, Object>>) compo.get("composition");
            List<String> manquants = lignes.stream()
                    .filter(l -> Boolean.TRUE.equals(l.get("obligatoire")) && (int) l.get("manque") > 0)
                    .map(l -> l.get("manque") + " " + l.get("categorie")).toList();
            if (manquants.isEmpty()) {
                continue;
            }
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("litId", cle);
            r.put("codeLit", lit.getCode());
            r.put("chambreId", chambreCle);
            r.put("codeChambre", lit.getChambre() == null ? null : lit.getChambre().getCode());
            r.put("modeleNom", compo.get("modeleNom"));
            r.put("manquants", manquants);
            r.put("occupe", occupe);
            r.put("nbPoses", poses.size());
            r.put("dernierePose", poses.isEmpty() ? null
                    : historiqueRepository.dernierePose(poses.stream().map(Linge::getId).toList()));
            resultat.add(r);
        }
        return resultat;
    }

    /** Signale (une fois par lit) les distributions interrompues depuis plus que le délai configuré. */
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    @Transactional(readOnly = true)
    public void signalerLitsIncomplets() {
        int delai = getDelaiMinutes();   // 0 = notification immédiate
        java.time.LocalDateTime limite = java.time.LocalDateTime.now().minusMinutes(delai);
        List<Map<String, Object>> incomplets = litsIncomplets(null, true);   // lits occupés avec modèle incomplet
        Set<Long> actuels = new java.util.HashSet<>();
        for (Map<String, Object> r : incomplets) {
            Long litId = (Long) r.get("litId");
            actuels.add(litId);
            java.time.LocalDateTime derniere = (java.time.LocalDateTime) r.get("dernierePose");
            // aucun linge posé : on compte le délai depuis la première détection du lit occupé incomplet
            if (derniere == null) {
                derniere = litsVusIncomplets.computeIfAbsent(litId, k -> java.time.LocalDateTime.now());
            }
            if ((delai == 0 || derniere.isBefore(limite)) && litsDejaSignales.add(litId)) {
                notificationService.notifierEcartReception("Distribution de lit incomplète",
                        "Lit " + r.get("codeLit") + " (modèle " + r.get("modeleNom") + ") occupé : il manque "
                                + String.join(", ", (List<String>) r.get("manquants")) + (delai > 0 ? " depuis plus de " + delai + " min" : "") + ".",
                        null);
            }
        }
        litsDejaSignales.retainAll(actuels);
        litsVusIncomplets.keySet().retainAll(actuels);   // un lit complété pourra être signalé à nouveau plus tard
    }

    /**
     * Validation de fin de distribution d'un lit ou d'une chambre : chaque lit qui suit un modèle doit avoir toutes
     * ses lignes obligatoires complètes. En STRICT, un lit incomplet est refusé ; en AVERTIR, il est signalé.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> validerDistribution(Long litId, Long chambreId) {
        List<LitDto> lits = new ArrayList<>();
        if (litId != null) {
            LitDto lit = chambreLitService.getLitById(litId);
            if (lit == null) {
                throw new BusinessException("Lit introuvable.");
            }
            lits.add(lit);
        } else if (chambreId != null) {
            lits.addAll(chambreLitService.getLitsByChambre(chambreId));
        } else {
            throw new BusinessException("Indiquez un lit ou une chambre.");
        }

        List<Map<String, Object>> resultats = new ArrayList<>();
        List<String> incomplets = new ArrayList<>();
        for (LitDto lit : lits) {
            Map<String, Object> compo = composition(lit.getId(), lit.getModeleLitId());
            if (compo == null) {
                continue;   // lit sans modèle : aucune obligation
            }
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> lignes = (List<Map<String, Object>>) compo.get("composition");
            List<String> manquants = lignes.stream()
                    .filter(l -> Boolean.TRUE.equals(l.get("obligatoire")) && (int) l.get("manque") > 0)
                    .map(l -> l.get("manque") + " " + l.get("categorie"))
                    .toList();
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("litId", lit.getId());
            r.put("codeLit", lit.getCode());
            r.put("modeleNom", compo.get("modeleNom"));
            r.put("complet", manquants.isEmpty());
            r.put("manquants", manquants);
            resultats.add(r);
            if (!manquants.isEmpty()) {
                incomplets.add("Lit " + lit.getCode() + " (modèle " + compo.get("modeleNom") + ") : il manque "
                        + String.join(", ", manquants));
            }
        }

        boolean strict = "STRICT".equals(getMode());
        if (!incomplets.isEmpty() && strict) {
            throw new BusinessException(String.join(" ; ", incomplets) + ".");
        }
        Map<String, Object> reponse = new LinkedHashMap<>();
        reponse.put("valide", incomplets.isEmpty());
        reponse.put("mode", getMode());
        reponse.put("lits", resultats);
        reponse.put("avertissements", incomplets);
        return reponse;
    }

    // ------------------------------------------------------------------ outils

    private Map<CategLinge, Integer> compterPoses(Long litCle) {
        Map<CategLinge, Integer> poses = new EnumMap<>(CategLinge.class);
        for (Linge l : lingeRepository.findByLitIdInAndEtat(List.of(litCle), EtatLinge.LIVRE)) {
            if (l.getCategorie() != null) {
                poses.merge(l.getCategorie(), 1, Integer::sum);
            }
        }
        return poses;
    }

    private String resume(List<ModeleLitLigne> lignes) {
        return lignes.stream().map(l -> l.getQuantite() + " " + l.getCategorie())
                .reduce((a, b) -> a + ", " + b).orElse("aucun linge");
    }

    private void enregistrerLignes(Long modeleId, List<ModeleLitDTO.Ligne> lignes) {
        if (lignes == null) {
            return;
        }
        Map<CategLinge, Integer> fusion = new EnumMap<>(CategLinge.class);
        Map<CategLinge, Boolean> obligatoires = new EnumMap<>(CategLinge.class);
        for (ModeleLitDTO.Ligne l : lignes) {
            if (l == null || l.getCategorie() == null || l.getQuantite() == null || l.getQuantite() <= 0) {
                throw new BusinessException("Chaque ligne doit avoir une catégorie et une quantité supérieure à zéro.");
            }
            fusion.merge(l.getCategorie(), l.getQuantite(), Integer::sum);
            obligatoires.merge(l.getCategorie(), l.getObligatoire() == null || l.getObligatoire(), Boolean::logicalOr);
        }
        fusion.forEach((c, q) -> ligneRepository.save(ModeleLitLigne.builder().modeleId(modeleId)
                .categorie(c).quantite(q).obligatoire(obligatoires.get(c)).build()));
    }

    private ModeleLit charger(Long id) {
        return modeleRepository.findById(id).orElseThrow(() -> new BusinessException("Modèle introuvable."));
    }

    private String nomValide(ModeleLitDTO d) {
        if (d == null || d.getNom() == null || d.getNom().isBlank()) {
            throw new BusinessException("Le nom du modèle est obligatoire.");
        }
        return d.getNom().trim();
    }

    private ModeleLitDTO versDto(ModeleLit m) {
        return ModeleLitDTO.builder()
                .id(m.getId()).nom(m.getNom()).description(m.getDescription()).actif(m.isActif())
                .nbLits((int) litRepository.countByModeleLitId(m.getId()))
                .lignes(ligneRepository.findByModeleIdOrderByCategorieAsc(m.getId()).stream()
                        .map(l -> ModeleLitDTO.Ligne.builder().categorie(l.getCategorie()).quantite(l.getQuantite())
                                .obligatoire(l.isObligatoire()).build())
                        .toList())
                .build();
    }
}
