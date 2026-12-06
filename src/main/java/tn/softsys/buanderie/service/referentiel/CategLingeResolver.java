package tn.softsys.buanderie.service.referentiel;

import java.text.Normalizer;
import java.util.List;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.RegleCategorieLinge;
import tn.softsys.buanderie.entity.enums.CategLinge;
import tn.softsys.buanderie.repository.RegleCategorieLingeRepository;

/**
 * Déduit la catégorie d'un linge de sa désignation, à partir des règles paramétrables
 * (table regles_categorie_linge). Sans règle en base, les règles par défaut s'appliquent.
 */
@Service
@RequiredArgsConstructor
public class CategLingeResolver {

    /** Résultat : catégorie proposée, ou « ignorer » quand l'article n'est pas du linge. */
    public record Resolution(CategLinge categorie, boolean ignorer, Long regleId) {}

    private final RegleCategorieLingeRepository repository;

    private volatile List<RegleCategorieLinge> cache;

    /** À appeler après toute modification des règles. */
    public void invalider() {
        cache = null;
    }

    private List<RegleCategorieLinge> regles() {
        List<RegleCategorieLinge> c = cache;
        if (c == null) {
            c = repository.findByActifTrueOrderByPrioriteAscIdAsc();
            if (c.isEmpty()) {
                c = reglesParDefaut();
            }
            cache = c;
        }
        return c;
    }

    public Resolution analyser(String designation) {
        String texte = normaliser(designation);
        if (texte.isEmpty()) {
            return new Resolution(CategLinge.AUTRE, false, null);
        }
        for (RegleCategorieLinge r : regles()) {
            String mot = normaliser(r.getMotCle());
            if (mot.isEmpty()) continue;
            boolean trouve = r.isDebutSeulement() ? texte.startsWith(mot) : texte.contains(mot);
            if (!trouve) continue;
            String mot2 = normaliser(r.getMotCle2());
            if (!mot2.isEmpty() && !texte.contains(mot2)) continue;
            if (r.isIgnorer()) {
                return new Resolution(null, true, r.getId());
            }
            return new Resolution(r.getCategorie() != null ? r.getCategorie() : CategLinge.AUTRE, false, r.getId());
        }
        return new Resolution(CategLinge.AUTRE, false, null);
    }

    /** Catégorie seule (AUTRE si aucune règle ne correspond ou si l'article est à ignorer). */
    public CategLinge resoudre(String designation) {
        Resolution r = analyser(designation);
        return r.ignorer() || r.categorie() == null ? CategLinge.AUTRE : r.categorie();
    }

    public static String normaliser(String valeur) {
        if (valeur == null) {
            return "";
        }
        return Normalizer.normalize(valeur, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('\'', ' ')
                .replace('’', ' ')
                .toUpperCase()
                .replaceAll("\\s+", " ")
                .trim();
    }

    // ───────────── Règles par défaut (aussi utilisées pour préremplir la table) ─────────────

    private static RegleCategorieLinge r(int priorite, String mot, String mot2, CategLinge categorie) {
        return RegleCategorieLinge.builder().priorite(priorite).motCle(mot).motCle2(mot2).categorie(categorie).build();
    }

    public static List<RegleCategorieLinge> reglesParDefaut() {
        return List.of(
                RegleCategorieLinge.builder().priorite(10).motCle("SIGLE").debutSeulement(true).ignorer(true).build(),
                r(20, "SAC A LINGE", null, CategLinge.AUTRE),
                r(30, "DRAP", "BAIN", CategLinge.SERVIETTE_BAIN),
                r(40, "SERVIETTE", "BAIN", CategLinge.SERVIETTE_BAIN),
                r(41, "SERVIETTE", "TABLE", CategLinge.SERVIETTE_TABLE),
                r(42, "SERVIETTE", null, CategLinge.SERVIETTE_VISAGE),
                r(50, "TAIE", null, CategLinge.TAIE_OREILLER),
                r(51, "OREILLET", null, CategLinge.TAIE_OREILLER),
                r(52, "OREILLER", null, CategLinge.TAIE_OREILLER),
                r(55, "CACHE", "COUETTE", CategLinge.HOUSSE),
                r(56, "HOUSSE", "COUETTE", CategLinge.HOUSSE),
                r(60, "COUETTE", null, CategLinge.COUETTE),
                r(70, "COUVERTURE", null, CategLinge.COUVERTURE),
                r(80, "HOUSSE", null, CategLinge.HOUSSE),
                r(90, "ALAISE", null, CategLinge.ALAISE),
                r(91, "PROTEGE", null, CategLinge.ALAISE),
                r(100, "CHAMP", "TABLE", CategLinge.CHAMP_TABLE),
                r(101, "CHAMP", null, CategLinge.CHAMP_OPERATOIRE),
                r(110, "DRAP", null, CategLinge.DRAP),
                r(120, "NAPPE", null, CategLinge.NAPPE),
                r(130, "PEIGNOIR", null, CategLinge.PEIGNOIR),
                r(140, "BLOUSE", null, CategLinge.UNIFORME),
                r(141, "TENUE", null, CategLinge.UNIFORME),
                r(142, "PYJAMA", null, CategLinge.UNIFORME),
                r(143, "CASAQUE", null, CategLinge.UNIFORME),
                r(144, "UNIFORME", null, CategLinge.UNIFORME)
        );
    }
}
