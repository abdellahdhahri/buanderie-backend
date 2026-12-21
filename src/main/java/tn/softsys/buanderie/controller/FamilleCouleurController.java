package tn.softsys.buanderie.controller;

import java.util.List;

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
    public ResponseEntity<FamilleCouleur> creer(@RequestBody CreationRequest r) {
        FamilleCouleur f = new FamilleCouleur();
        f.setNom(r.getNom());
        f.setActif(r.getActif() == null || r.getActif());
        @SuppressWarnings("unchecked")
        FamilleCouleur creee = (FamilleCouleur) service.creerAvecCouleurs(f, r.getCouleurIds()).get("famille");
        return ResponseEntity.status(HttpStatus.CREATED).body(creee);
    }

    @PutMapping("/{id}")
    public FamilleCouleur modifier(@PathVariable Long id, @RequestBody FamilleCouleur f) {
        return service.modifier(id, f);
    }

    @PutMapping("/{id}/couleurs")
    public java.util.Map<String, Object> affecterCouleurs(@PathVariable Long id, @RequestBody AffectationRequest r) {
        return service.affecterCouleurs(id, r.getCouleurIds(), Boolean.TRUE.equals(r.getRetirerAutres()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }

    @lombok.Data
    public static class AffectationRequest {
        private List<Long> couleurIds;
        private Boolean retirerAutres;
    }

    @lombok.Data
    public static class CreationRequest {
        private String nom;
        private Boolean actif;
        private List<Long> couleurIds;
    }
}
