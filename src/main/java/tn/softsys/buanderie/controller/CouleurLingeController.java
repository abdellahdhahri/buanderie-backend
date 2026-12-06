package tn.softsys.buanderie.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.CouleurLinge;
import tn.softsys.buanderie.entity.enums.ModeTriCouleur;
import tn.softsys.buanderie.service.management.CouleurLingeService;

/** Palette de couleurs, affectation aux linges et réglage du tri par couleur. */
@RestController
@RequestMapping("/api/couleurs")
@RequiredArgsConstructor
public class CouleurLingeController {

    private final CouleurLingeService service;
    private final tn.softsys.buanderie.service.management.TriParametreService triParametres;

    @GetMapping
    public List<CouleurLinge> lister(@RequestParam(defaultValue = "false") boolean actives) {
        return service.lister(actives);
    }

    @PostMapping
    public ResponseEntity<CouleurLinge> creer(@RequestBody CouleurLinge c) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.creer(c));
    }

    @PutMapping("/{id}")
    public CouleurLinge modifier(@PathVariable Long id, @RequestBody CouleurLinge c) {
        return service.modifier(id, c);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }

    /** Applique une couleur à une sélection de linges (couleurId absent ou null : retire la couleur). */
    @PutMapping("/appliquer")
    public Map<String, Object> appliquer(@RequestBody AppliquerRequest request) {
        return service.appliquer(request.getIds(), request.getCouleurId());
    }

    @GetMapping("/mode-tri")
    public Map<String, Object> getModeTri() {
        return Map.of("mode", triParametres.modeCouleur().name());
    }

    @PutMapping("/mode-tri")
    public Map<String, Object> setModeTri(@RequestBody Map<String, String> corps) {
        String valeur = corps.get("mode");
        ModeTriCouleur mode;
        try {
            mode = valeur == null ? null : ModeTriCouleur.valueOf(valeur.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            mode = null;
        }
        return Map.of("mode", triParametres.definirModeCouleur(mode).name());
    }

    @Data
    public static class AppliquerRequest {
        private List<Long> ids;
        private Long couleurId;
    }
}
