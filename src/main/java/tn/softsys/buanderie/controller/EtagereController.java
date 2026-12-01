package tn.softsys.buanderie.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.Etagere;
import tn.softsys.buanderie.entity.enums.CategLinge;
import tn.softsys.buanderie.service.management.EtagereService;

@RestController
@RequestMapping("/api/etageres")
@RequiredArgsConstructor
public class EtagereController {

    private final EtagereService service;

    // ── Gestion (admin) ──
    @PostMapping
    public ResponseEntity<Etagere> creer(@RequestBody Etagere e) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.creer(e));
    }

    @PutMapping("/{id}")
    public Etagere modifier(@PathVariable Long id, @RequestBody Etagere e) {
        return service.modifier(id, e);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }

    // ── Consultation / recherche rapide ──
    /** Filtres : serviceId, actif, q (code, code-barres, service), statut=VIDE|DISPONIBLE|PLEINE. */
    @GetMapping
    public List<Map<String, Object>> rechercher(
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) Boolean actif,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String statut) {
        return service.rechercher(serviceId, actif, q, statut);
    }

    /** Détail par id ou par code-barres d'étagère (scan). */
    @GetMapping("/{idOuCode}")
    public Map<String, Object> detail(@PathVariable String idOuCode) {
        return service.detail(idOuCode);
    }

    /** Contenu d'une étagère (id ou code-barres) : filtres categorie, q. */
    @GetMapping("/{idOuCode}/linges")
    public Map<String, Object> contenu(
            @PathVariable String idOuCode,
            @RequestParam(required = false) CategLinge categorie,
            @RequestParam(required = false) String q) {
        return service.contenu(idOuCode, categorie, q);
    }

    /** Où est ce linge ? (code-barres ou RFID) */
    @GetMapping("/localiser")
    public Map<String, Object> localiser(@RequestParam String codeOuTag) {
        return service.localiser(codeOuTag);
    }

    /** Étagère suggérée pour un linge plié. */
    @GetMapping("/suggestion")
    public Map<String, Object> suggerer(@RequestParam String codeOuTag) {
        return service.suggerer(codeOuTag);
    }

    // ── Rangement ──
    /** Range un linge plié. codeBarreEtagere absent = étagère suggérée. forcer=true = ignorer le contrôle du service. */
    @PostMapping("/ranger")
    public Map<String, Object> ranger(
            @RequestParam String codeOuTag,
            @RequestParam String matriculeAgent,
            @RequestParam(required = false) String codeBarreEtagere,
            @RequestParam(defaultValue = "false") boolean forcer) {
        return service.rangerParCodes(codeOuTag, codeBarreEtagere, matriculeAgent, forcer);
    }

    /** Range un linge en réclamation (hors service) sur une étagère hors service. codeBarreEtagere absent = première disponible. */
    @PostMapping("/ranger-hors-service")
    public Map<String, Object> rangerHorsService(
            @RequestParam String codeOuTag,
            @RequestParam(required = false) String matriculeAgent,
            @RequestParam(required = false) String codeBarreEtagere) {
        return service.rangerHorsServiceParCodes(codeOuTag, codeBarreEtagere, matriculeAgent);
    }

    @PostMapping("/retirer")
    public Map<String, Object> retirer(@RequestParam String codeOuTag) {
        return service.retirer(codeOuTag);
    }
}
