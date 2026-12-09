package tn.softsys.buanderie.controller;

import tn.softsys.buanderie.dto.BacScanResponse;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.softsys.buanderie.entity.CycleLavage;
import tn.softsys.buanderie.entity.CycleLavageItem;
import tn.softsys.buanderie.entity.enums.StatutCycle;
import tn.softsys.buanderie.repository.CycleLavageItemRepository;
import tn.softsys.buanderie.repository.CycleLavageRepository;
import tn.softsys.buanderie.service.Process.CycleLavageService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/lavage")
@RequiredArgsConstructor
public class CycleLavageController {

    private final CycleLavageService cycleService;
    private final CycleLavageItemRepository cycleLavageItemRepository;
    private final CycleLavageRepository cycleRepo;
    private final tn.softsys.buanderie.service.management.ProduitNettoyageService produitService;
    private final tn.softsys.buanderie.service.management.ProduitLavageControleService controleProduits;
    @GetMapping("/cycles")
    public ResponseEntity<List<CycleLavage>> getAllCycles() {
        return ResponseEntity.ok(cycleService.getAllCycles());
    }
    @GetMapping("/cycles/{id}")
    public ResponseEntity<CycleLavage> getCycleById(@PathVariable Long id) {
        return ResponseEntity.ok(cycleService.getCycleById(id));
    }

    @GetMapping("/cycles/{id}/linges")
    public ResponseEntity<List<Map<String, Object>>> getLingeDuCycle(
            @PathVariable Long id) {
        return ResponseEntity.ok(cycleService.getLingeDuCycle(id));
    }

    @GetMapping("/cycles/statut/{statut}")
    public ResponseEntity<List<CycleLavage>> getByStatut(
            @PathVariable StatutCycle statut) {
        return ResponseEntity.ok(cycleRepo.findByStatut(statut));
    }


    /** Lavage direct d'un bac infecté (désinfection), sans tri ni lot. Produits : codes-barres scannés (codesProduits). */
    @PostMapping("/start-bac-infecte")
    public ResponseEntity<CycleLavage> startCycleBacInfecte(
            @RequestParam String codeMachine,
            @RequestParam String codeBac,
            @RequestParam String matriculeAgent,
            @RequestParam(required = false) Double poidsCharge,
            @RequestParam(required = false) List<String> codesProduits,
            @RequestParam(required = false) List<Long> produitIds
    ) {
        var produits = controleProduits.valider(codeBac, codesProduits, produitIds, true);
        CycleLavage cycle = cycleService.startCycleBacInfecte(
                codeMachine,
                codeBac,
                matriculeAgent,
                poidsCharge
        );
        produitService.associer(cycle, produits);
        return ResponseEntity.ok(cycle);
    }

    /** Scan d'un produit avant le lavage : refusé s'il n'est pas autorisé pour ce bac. */
    @GetMapping("/produit/scanner")
    public ResponseEntity<Map<String, Object>> scannerProduit(
            @RequestParam String codeBac,
            @RequestParam String codeProduit,
            @RequestParam(defaultValue = "false") boolean infecte
    ) {
        return ResponseEntity.ok(controleProduits.scanner(codeBac, codeProduit, infecte));
    }

    /** Produits autorisés pour ce bac (aide à l'écran). */
    @GetMapping("/produits-autorises")
    public ResponseEntity<Map<String, Object>> produitsAutorises(@RequestParam String codeBac) {
        return ResponseEntity.ok(controleProduits.autorises(codeBac));
    }


    @GetMapping("/scan-bac/{codeBac}")
    public ResponseEntity<BacScanResponse> scanBac(@PathVariable String codeBac) {
        return ResponseEntity.ok(cycleService.scanBac(codeBac));
    }

    /** Lavage d'un bac de tri (circuit blanc). Produits : codes-barres scannés (codesProduits). */
    @PostMapping("/start-bac")
    public ResponseEntity<CycleLavage> startCycleBac(
            @RequestParam String codeMachine,
            @RequestParam String codeBac,
            @RequestParam String matriculeAgent,
            @RequestParam(required = false) Double poidsCharge,
            @RequestParam(required = false) List<String> codesProduits,
            @RequestParam(required = false) List<Long> produitIds
    ) {
        var produits = controleProduits.valider(codeBac, codesProduits, produitIds, false);
        CycleLavage cycle = cycleService.startCycleBac(codeMachine, codeBac, matriculeAgent, poidsCharge);
        produitService.associer(cycle, produits);
        return ResponseEntity.ok(cycle);
    }

    /**
     * Deuxième lavage : relance les linges associés à un cycle terminé dans un nouveau cycle.
     * Produits optionnels (codes-barres ou identifiants), programme optionnel (sinon celui du cycle d'origine).
     */
    @PostMapping("/cycles/{cycleId}/relancer")
    public ResponseEntity<CycleLavage> relancerCycle(
            @PathVariable Long cycleId,
            @RequestParam String codeMachine,
            @RequestParam String matriculeAgent,
            @RequestParam(required = false) Long programmeId,
            @RequestParam(required = false) List<String> codesProduits,
            @RequestParam(required = false) List<Long> produitIds
    ) {
        java.util.List<tn.softsys.buanderie.entity.ProduitNettoyage> produits = new java.util.ArrayList<>();
        if (produitIds != null && !produitIds.isEmpty()) {
            produits.addAll(produitService.verifier(produitIds));
        }
        if (codesProduits != null) {
            for (String code : codesProduits) {
                var p = produitService.getParCode(code);
                if (produits.stream().noneMatch(x -> x.getId().equals(p.getId()))) {
                    produits.add(p);
                }
            }
        }
        CycleLavage cycle = cycleService.relancerCycle(cycleId, codeMachine, matriculeAgent, programmeId);
        produitService.associer(cycle, produits);
        return ResponseEntity.ok(cycle);
    }

    /** Produits de nettoyage utilisés dans ce cycle. */
    @GetMapping("/cycles/{id}/produits")
    public ResponseEntity<List<tn.softsys.buanderie.entity.ProduitNettoyage>> produitsDuCycle(@PathVariable Long id) {
        return ResponseEntity.ok(produitService.produitsDuCycle(id));
    }

    @PostMapping("/{cycleId}/add-bac")
    public ResponseEntity<CycleLavage> addBacToCycle(
            @PathVariable Long cycleId,
            @RequestParam String codeBac,
            @RequestParam(required = false) Double poidsCharge
    ) {
        // Le bac ajouté doit accepter les produits déjà utilisés par le cycle
        controleProduits.verifierBacPourCycle(codeBac, produitService.produitsDuCycle(cycleId));
        return ResponseEntity.ok(cycleService.addBacToCycle(cycleId, codeBac, poidsCharge));
    }

    @PutMapping("/{cycleId}/finish")
    public ResponseEntity<CycleLavage> finishCycle(
            @PathVariable Long cycleId,
            @RequestParam(required = false) String codeBac
    ) {

        return ResponseEntity.ok(
                cycleService.finishCycle(cycleId, codeBac)
        );
    }

    @GetMapping("/cycles/{id}/items")
    public List<CycleLavageItem> getItems(@PathVariable Long id) {
        return cycleLavageItemRepository.findByCycleLavage_Id(id);
    }
}