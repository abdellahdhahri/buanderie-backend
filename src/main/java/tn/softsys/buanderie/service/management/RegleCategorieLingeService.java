package tn.softsys.buanderie.service.management;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.entity.RegleCategorieLinge;
import tn.softsys.buanderie.entity.enums.CategLinge;
import tn.softsys.buanderie.entity.enums.SourceDonnee;
import tn.softsys.buanderie.exception.BusinessException;
import tn.softsys.buanderie.exception.ResourceNotFoundException;
import tn.softsys.buanderie.repository.LingeRepository;
import tn.softsys.buanderie.repository.RegleCategorieLingeRepository;
import tn.softsys.buanderie.service.referentiel.CategLingeResolver;

/** Gestion des règles de reconnaissance des catégories de linge et recalcul des catégories existantes. */
@Service
@RequiredArgsConstructor
public class RegleCategorieLingeService {

    private static final int MAX_CHANGEMENTS_AFFICHES = 500;

    private final RegleCategorieLingeRepository repository;
    private final CategLingeResolver resolver;
    private final LingeRepository lingeRepository;

    /** Au premier démarrage, la table est préremplie avec les règles par défaut. */
    @EventListener(ApplicationReadyEvent.class)
    public void initialiser() {
        try {
            if (repository.count() == 0) {
                repository.saveAll(CategLingeResolver.reglesParDefaut());
                resolver.invalider();
            }
        } catch (Exception e) {
            System.err.println("Initialisation des règles de catégories échouée : " + e.getMessage());
        }
    }

    public List<RegleCategorieLinge> lister() {
        return repository.findAllByOrderByPrioriteAscIdAsc();
    }

    @Transactional
    public RegleCategorieLinge creer(RegleCategorieLinge r) {
        valider(r);
        r.setId(null);
        RegleCategorieLinge sauvee = repository.save(r);
        resolver.invalider();
        return sauvee;
    }

    @Transactional
    public RegleCategorieLinge modifier(Long id, RegleCategorieLinge r) {
        RegleCategorieLinge e = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Règle de catégorie", id));
        valider(r);
        e.setMotCle(r.getMotCle());
        e.setMotCle2(r.getMotCle2());
        e.setDebutSeulement(r.isDebutSeulement());
        e.setCategorie(r.getCategorie());
        e.setIgnorer(r.isIgnorer());
        e.setPriorite(r.getPriorite());
        e.setActif(r.isActif());
        RegleCategorieLinge sauvee = repository.save(e);
        resolver.invalider();
        return sauvee;
    }

    @Transactional
    public void supprimer(Long id) {
        if (!repository.existsById(id)) {
            throw new ResourceNotFoundException("Règle de catégorie", id);
        }
        repository.deleteById(id);
        resolver.invalider();
    }

    private void valider(RegleCategorieLinge r) {
        if (r.getMotCle() == null || r.getMotCle().isBlank()) {
            throw new BusinessException("Le mot-clé est obligatoire.");
        }
        r.setMotCle(r.getMotCle().trim());
        r.setMotCle2(r.getMotCle2() == null || r.getMotCle2().isBlank() ? null : r.getMotCle2().trim());
        if (r.isIgnorer()) {
            r.setCategorie(null);
        } else if (r.getCategorie() == null) {
            throw new BusinessException("Choisissez une catégorie, ou cochez « ignorer » pour exclure l'article.");
        }
    }

    /** Test d'une désignation : quelle catégorie serait proposée, et par quelle règle. */
    public Map<String, Object> tester(String designation) {
        CategLingeResolver.Resolution res = resolver.analyser(designation);
        Map<String, Object> rep = new LinkedHashMap<>();
        rep.put("designation", designation);
        rep.put("ignorer", res.ignorer());
        rep.put("categorie", res.categorie() != null ? res.categorie().name() : null);
        rep.put("regleId", res.regleId());
        return rep;
    }

    /**
     * Recalcule la catégorie des linges importés. simulation = true : rien n'est enregistré.
     * portee AUTRE : seuls les linges classés AUTRE ou sans catégorie ; TOUS : tous les linges importés.
     */
    @Transactional
    public Map<String, Object> recalculer(boolean simulation, String portee) {
        boolean tous = "TOUS".equalsIgnoreCase(portee);
        List<Map<String, Object>> changements = new ArrayList<>();
        Map<String, Integer> parCategorie = new TreeMap<>();
        int examines = 0;
        int modifies = 0;
        int ignores = 0;

        for (Linge l : lingeRepository.findBySource(SourceDonnee.EXTERNE)) {
            CategLinge actuelle = l.getCategorie();
            if (!tous && actuelle != null && actuelle != CategLinge.AUTRE) continue;
            examines++;

            CategLingeResolver.Resolution res = resolver.analyser(l.getDesignation());
            if (res.ignorer()) {
                ignores++;
                continue;
            }
            CategLinge cible = res.categorie() != null ? res.categorie() : CategLinge.AUTRE;
            if (cible == actuelle) continue;

            modifies++;
            parCategorie.merge(cible.name(), 1, Integer::sum);
            if (changements.size() < MAX_CHANGEMENTS_AFFICHES) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("lingeId", l.getId());
                m.put("codeBarre", l.getCodeBarre());
                m.put("designation", l.getDesignation());
                m.put("avant", actuelle != null ? actuelle.name() : null);
                m.put("apres", cible.name());
                changements.add(m);
            }
            if (!simulation) {
                l.setCategorie(cible);
                lingeRepository.save(l);
            }
        }

        Map<String, Object> rep = new LinkedHashMap<>();
        rep.put("simulation", simulation);
        rep.put("portee", tous ? "TOUS" : "AUTRE");
        rep.put("nbExamines", examines);
        rep.put("nbModifies", modifies);
        rep.put("nbIgnores", ignores);
        rep.put("parCategorieCible", parCategorie);
        rep.put("changements", changements);
        return rep;
    }
}
