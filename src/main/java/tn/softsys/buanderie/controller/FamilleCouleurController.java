package tn.softsys.buanderie.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.FamilleCouleur;
import tn.softsys.buanderie.service.management.FamilleCouleurService;

@RestController
@RequestMapping("/api/familles-couleur")
@RequiredArgsConstructor
public class FamilleCouleurController {

    private final FamilleCouleurService service;

    @GetMapping
    public List<FamilleCouleur> lister(@RequestParam(defaultValue = "false") boolean actives) {
        return service.lister(actives);
    }

    @PostMapping
    public ResponseEntity<FamilleCouleur> creer(@RequestBody FamilleCouleur f) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.creer(f));
    }

    @PutMapping("/{id}")
    public FamilleCouleur modifier(@PathVariable Long id, @RequestBody FamilleCouleur f) {
        return service.modifier(id, f);
    }

    /** Affecte plusieurs couleurs à la famille en une fois. */
    @PutMapping("/{id}/couleurs")
    public Map<String, Object> affecterCouleurs(@PathVariable Long id, @RequestBody AffecterCouleursRequest request) {
        return service.affecterCouleurs(id, request.getCouleurIds(), request.isRetirerAutres());
    }

    @lombok.Data
    public static class AffecterCouleursRequest {
        private List<Long> couleurIds;
        private boolean retirerAutres = false;
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }
}
