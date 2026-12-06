package tn.softsys.buanderie.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.RegleCategorieLinge;
import tn.softsys.buanderie.service.management.RegleCategorieLingeService;

/** Paramétrage de la reconnaissance des catégories de linge à partir de la désignation. */
@RestController
@RequestMapping("/api/regles-categories")
@RequiredArgsConstructor
public class RegleCategorieLingeController {

    private final RegleCategorieLingeService service;

    @GetMapping
    public List<RegleCategorieLinge> lister() {
        return service.lister();
    }

    @PostMapping
    public ResponseEntity<RegleCategorieLinge> creer(@RequestBody RegleCategorieLinge r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.creer(r));
    }

    @PutMapping("/{id}")
    public RegleCategorieLinge modifier(@PathVariable Long id, @RequestBody RegleCategorieLinge r) {
        return service.modifier(id, r);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }

    /** Quelle catégorie serait proposée pour cette désignation ? */
    @GetMapping("/tester")
    public Map<String, Object> tester(@RequestParam String designation) {
        return service.tester(designation);
    }

    /** Recalcule la catégorie des linges importés. portee : AUTRE (défaut) ou TOUS. simulation : true par défaut. */
    @PostMapping("/recalculer")
    public Map<String, Object> recalculer(@RequestParam(defaultValue = "true") boolean simulation,
                                          @RequestParam(defaultValue = "AUTRE") String portee) {
        return service.recalculer(simulation, portee);
    }
}
