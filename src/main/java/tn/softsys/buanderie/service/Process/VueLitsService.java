package tn.softsys.buanderie.service.Process;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.entity.Lit;
import tn.softsys.buanderie.entity.ModeleLit;
import tn.softsys.buanderie.entity.enums.EtatLinge;
import tn.softsys.buanderie.repository.LingeVueRepository;
import tn.softsys.buanderie.repository.LitRepository;
import tn.softsys.buanderie.repository.ModeleLitRepository;
import tn.softsys.buanderie.repository.ServiceRepository;
import tn.softsys.buanderie.service.management.ModeleLitService;
import tn.softsys.buanderie.service.referentiel.CleReferentiel;

@Service
@RequiredArgsConstructor
public class VueLitsService {

    private final LitRepository litRepository;
    private final LingeVueRepository lingeRepository;
    private final ModeleLitRepository modeleRepository;
    private final ServiceRepository serviceRepository;
    private final ModeleLitService modeleLitService;

    @Transactional(readOnly = true)
    public Map<String, Object> vue(Long serviceId, Long chambreId, Boolean occupe, Boolean vide, Boolean infecte,
                                   String q, boolean detail, int page, int size) {
        // linges posés (état LIVRE) groupés par clé de lit : une seule requête pour tous les lits
        Map<Long, List<Linge>> parLit = lingeRepository.findPosesSurLits(EtatLinge.LIVRE).stream()
                .collect(Collectors.groupingBy(Linge::getLitId));
        Map<Long, String> modeles = new HashMap<>();
        modeleRepository.findAll().forEach((ModeleLit m) -> modeles.put(m.getId(), m.getNom()));
        Map<Long, String> services = new HashMap<>();
        serviceRepository.findAll().forEach(s -> services.put(s.getId(), s.getNom()));

        String recherche = q == null ? null : q.trim().toLowerCase();
        List<Map<String, Object>> lignes = new ArrayList<>();
        int nbVides = 0;
        int nbOccupes = 0;
        int nbLinges = 0;

        for (Lit lit : litRepository.findAll()) {
            if (Boolean.FALSE.equals(lit.getActif())) {
                continue;
            }
            Long cle = CleReferentiel.cle(lit);
            Long chambreCle = lit.getChambre() == null ? null : CleReferentiel.cle(lit.getChambre());
            Long svc = lit.getChambre() == null ? null : lit.getChambre().getServiceId();
            if (serviceId != null && !serviceId.equals(svc)) continue;
            if (chambreId != null && !chambreId.equals(chambreCle)) continue;
            if (infecte != null && infecte != Boolean.TRUE.equals(lit.getInfecte())) continue;
            if (recherche != null && !recherche.isEmpty()
                    && (lit.getCode() == null || !lit.getCode().toLowerCase().contains(recherche))) continue;

            List<Linge> poses = parLit.getOrDefault(cle, List.of());
            boolean estVide = poses.isEmpty();
            boolean estOccupe = lit.getEtatExterne() != null ? lit.getEtatExterne() == 2 : !estVide;
            if (vide != null && vide != estVide) continue;
            if (occupe != null && occupe != estOccupe) continue;

            if (estVide) nbVides++;
            if (estOccupe) nbOccupes++;
            nbLinges += poses.size();

            Map<String, Object> r = new LinkedHashMap<>();
            r.put("litId", cle);
            r.put("codeLit", lit.getCode());
            r.put("chambreId", chambreCle);
            r.put("codeChambre", lit.getChambre() == null ? null : lit.getChambre().getCode());
            r.put("serviceId", svc);
            r.put("serviceNom", svc == null ? null : services.get(svc));
            r.put("infecte", Boolean.TRUE.equals(lit.getInfecte()));
            r.put("occupe", estOccupe);
            r.put("litVide", estVide);
            r.put("modeleId", lit.getModeleLitId());
            r.put("modeleNom", lit.getModeleLitId() == null ? null : modeles.get(lit.getModeleLitId()));
            r.put("nbLinges", poses.size());
            Map<String, Long> parCategorie = new LinkedHashMap<>();
            poses.stream().filter(l -> l.getCategorie() != null)
                    .collect(Collectors.groupingBy(l -> l.getCategorie().name(), java.util.TreeMap::new, Collectors.counting()))
                    .forEach(parCategorie::put);
            r.put("parCategorie", parCategorie);
            r.put("linges", poses.stream().map(l -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("lingeId", l.getId());
                m.put("codeBarre", l.getCodeBarre());
                m.put("designation", l.getDesignation());
                m.put("categorie", l.getCategorie() == null ? null : l.getCategorie().name());
                return m;
            }).toList());
            if (detail && lit.getModeleLitId() != null) {
                r.put("modeleLit", modeleLitService.composition(cle, lit.getModeleLitId()));
            }
            lignes.add(r);
        }

        lignes.sort((a, b) -> String.valueOf(a.get("codeLit")).compareToIgnoreCase(String.valueOf(b.get("codeLit"))));
        int taille = Math.min(Math.max(size, 1), 200);
        int total = lignes.size();
        int totalPages = (int) Math.ceil(total / (double) taille);
        int p = Math.max(page, 0);
        int de = Math.min(p * taille, total);
        int a = Math.min(de + taille, total);

        Map<String, Object> resume = new LinkedHashMap<>();
        resume.put("nbLits", total);
        resume.put("nbOccupes", nbOccupes);
        resume.put("nbVides", nbVides);
        resume.put("nbLingesPoses", nbLinges);

        Map<String, Object> reponse = new LinkedHashMap<>();
        reponse.put("page", p);
        reponse.put("size", taille);
        reponse.put("total", total);
        reponse.put("totalPages", totalPages);
        reponse.put("resume", resume);
        reponse.put("lits", lignes.subList(de, a));
        return reponse;
    }
}
