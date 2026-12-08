package tn.softsys.buanderie.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.softsys.buanderie.service.Reporting.AnalytiqueDashboardService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final AnalytiqueDashboardService service;
    private final tn.softsys.buanderie.service.management.ModeleLitService modeleLitService;

    @GetMapping("/analytique")
    public ResponseEntity<Map<String, Object>> getDashboardComplet() {
        return ResponseEntity.ok(service.getDashboardComplet());
    }

    @GetMapping("/kpis")
    public ResponseEntity<Map<String, Object>> getKpis() {
        return ResponseEntity.ok(service.getKpis());
    }

    @GetMapping("/stock")
    public ResponseEntity<List<Map<String, Object>>> getStock() {
        return ResponseEntity.ok(service.getStockParService());
    }


    @GetMapping("/alertes")
    public ResponseEntity<Map<String, Object>> getAlertes() {
        return ResponseEntity.ok(service.getAlertes());
    }

    /** Linges manquants. Filtres : serviceId, q. */
    @GetMapping("/linges-manquants")
    public ResponseEntity<Map<String, Object>> getLingesManquants(
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) String q) {
        return ResponseEntity.ok(service.getLingesManquants(serviceId, q));
    }

    /** Linges en réclamation (trou, déchiré…) avec leur étagère hors service. Filtres : type, categorie, q. */
    @GetMapping("/linges-reclames")
    public ResponseEntity<Map<String, Object>> getLingesReclames(
            @RequestParam(required = false) tn.softsys.buanderie.entity.enums.TypeReclamation type,
            @RequestParam(required = false) tn.softsys.buanderie.entity.enums.CategLinge categorie,
            @RequestParam(required = false) String q) {
        return ResponseEntity.ok(service.getLingesReclames(type, categorie, q));
    }

    /** Fréquence d'utilisation des produits de lavage sur les N derniers jours. */
    @GetMapping("/produits-frequence")
    public ResponseEntity<Map<String, Object>> getFrequenceProduits(
            @RequestParam(defaultValue = "30") int jours) {
        return ResponseEntity.ok(service.getFrequenceProduits(jours));
    }

    /** Agents actifs : jours (1 = aujourd'hui), minutesActif = seuil pour « actif maintenant ». */
    @GetMapping("/agents-actifs")
    public ResponseEntity<Map<String, Object>> getAgentsActifs(
            @RequestParam(defaultValue = "1") int jours,
            @RequestParam(defaultValue = "30") int minutesActif) {
        return ResponseEntity.ok(service.getAgentsActifs(jours, minutesActif));
    }

    @GetMapping("/distribution")
    public ResponseEntity<Map<String, Object>> getDistribution() {
        return ResponseEntity.ok(service.getDistribution());
    }

    @GetMapping("/lits-occupes-incomplets")
    public ResponseEntity<Map<String, Object>> getLitsOccupesIncomplets(
            @RequestParam(required = false) Long chambreId) {
        List<Map<String, Object>> lits = modeleLitService.litsIncomplets(chambreId, true);
        return ResponseEntity.ok(Map.of("nombre", lits.size(), "lits", lits));
    }
}
