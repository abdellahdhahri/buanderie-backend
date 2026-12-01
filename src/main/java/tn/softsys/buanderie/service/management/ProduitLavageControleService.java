package tn.softsys.buanderie.service.management;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.Bac;
import tn.softsys.buanderie.entity.ProduitNettoyage;
import tn.softsys.buanderie.entity.enums.TypeBac;
import tn.softsys.buanderie.exception.BusinessException;
import tn.softsys.buanderie.exception.ResourceNotFoundException;
import tn.softsys.buanderie.repository.BacRepository;
import tn.softsys.buanderie.repository.ProduitNettoyageRepository;
import tn.softsys.buanderie.service.Process.CycleLavageService;


@Service
@RequiredArgsConstructor
public class ProduitLavageControleService {

    private final BacRepository bacRepository;
    private final ProduitNettoyageRepository produitRepository;
    private final ProduitNettoyageService produitService;
    private final CycleLavageService cycleService;

    /** Critère de lavage d'un bac : INFECTE (prioritaire), sinon groupe de lavage BLANC ou COULEUR. */
    @Transactional(readOnly = true)
    public String critereDuBac(String codeBac, boolean infecteForce) {
        Bac bac = bacRepository.findByCode(codeBac)
                .or(() -> bacRepository.findByRfidTag(codeBac))
                .orElseThrow(() -> new ResourceNotFoundException("Bac", "code", codeBac));
        if (infecteForce || bac.getTypebac() == TypeBac.INFECTE) {
            return "INFECTE";
        }
        return cycleService.groupeDuBac(bac).name();
    }

    /** Produits actifs autorisés pour ce bac (aide à l'écran). */
    @Transactional(readOnly = true)
    public Map<String, Object> autorises(String codeBac) {
        String critere = critereDuBac(codeBac, false);
        List<Map<String, Object>> produits = new ArrayList<>();
        for (ProduitNettoyage p : produitRepository.findByActifTrueOrderByDesignationAsc()) {
            if (p.autorisePour(critere)) produits.add(resume(p));
        }
        Map<String, Object> rep = new LinkedHashMap<>();
        rep.put("critere", critere);
        rep.put("libelle", libelle(critere));
        rep.put("produits", produits);
        return rep;
    }

    /** Scan d'un produit : valide s'il existe, est actif et autorisé pour ce bac ; sinon erreur explicite. */
    @Transactional(readOnly = true)
    public Map<String, Object> scanner(String codeBac, String codeProduit, boolean infecteForce) {
        String critere = critereDuBac(codeBac, infecteForce);
        ProduitNettoyage p = produitService.getParCode(codeProduit);
        exigerAutorise(p, critere);
        Map<String, Object> rep = new LinkedHashMap<>(resume(p));
        rep.put("valide", true);
        rep.put("critere", critere);
        return rep;
    }


    @Transactional(readOnly = true)
    public List<ProduitNettoyage> valider(String codeBac, List<String> codesProduits, List<Long> produitIds,
                                          boolean infecteForce) {
        String critere = critereDuBac(codeBac, infecteForce);

        Set<Long> vus = new LinkedHashSet<>();
        List<ProduitNettoyage> produits = new ArrayList<>();
        if (codesProduits != null) {
            for (String code : codesProduits) {
                if (code == null || code.isBlank()) continue;
                ProduitNettoyage p = produitService.getParCode(code);
                if (vus.add(p.getId())) produits.add(p);
            }
        }
        for (ProduitNettoyage p : produitService.verifier(produitIds)) {
            if (vus.add(p.getId())) produits.add(p);
        }

        for (ProduitNettoyage p : produits) {
            exigerAutorise(p, critere);
        }

        if (produits.isEmpty()) {
            boolean produitsParametres = produitRepository.findByActifTrueOrderByDesignationAsc().stream()
                    .anyMatch(p -> p.autorisePour(critere));
            if (produitsParametres) {
                throw new BusinessException("Scannez au moins un produit autorisé pour un bac " + libelle(critere) + ".");
            }
        }
        return produits;
    }

    /** Un bac qui rejoint un cycle en cours doit accepter les produits déjà utilisés par ce cycle. */
    @Transactional(readOnly = true)
    public void verifierBacPourCycle(String codeBac, List<ProduitNettoyage> produitsDuCycle) {
        String critere = critereDuBac(codeBac, false);
        for (ProduitNettoyage p : produitsDuCycle) {
            if (!p.autorisePour(critere)) {
                throw new BusinessException("Ce bac (" + libelle(critere) + ") ne peut pas rejoindre ce cycle : le produit « "
                        + p.getDesignation() + " » n'est pas autorisé pour un bac " + libelle(critere) + ".");
            }
        }
    }

    private void exigerAutorise(ProduitNettoyage p, String critere) {
        if (!p.autorisePour(critere)) {
            throw new BusinessException("Produit « " + p.getDesignation() + " » non autorisé pour un bac "
                    + libelle(critere) + ".");
        }
    }

    private static String libelle(String critere) {
        return switch (critere) {
            case "INFECTE" -> "infecté";
            case "BLANC" -> "blanc";
            case "COULEUR" -> "couleur";
            default -> critere;
        };
    }

    private static Map<String, Object> resume(ProduitNettoyage p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("produitId", p.getId());
        m.put("designation", p.getDesignation());
        m.put("codeBarre", p.getCodeBarre());
        m.put("dosage", p.getDosage());
        m.put("dilution", p.getDilution());
        m.put("utilisePour", p.getUtilisePour());
        return m;
    }
}
