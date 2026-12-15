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


    @GetMapping
    public List<Map<String, Object>> rechercher(
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) Boolean actif,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String statut) {
        return service.rechercher(serviceId, actif, q, statut);
    }

    @GetMapping("/{idOuCode}")
    public Map<String, Object> detail(@PathVariable String idOuCode) {
        return service.detail(idOuCode);
    }

    @GetMapping("/{idOuCode}/linges")
    public Map<String, Object> contenu(
            @PathVariable String idOuCode,
            @RequestParam(required = false) CategLinge categorie,
            @RequestParam(required = false) String q) {
        return service.contenu(idOuCode, categorie, q);
    }

    @GetMapping("/localiser")
    public Map<String, Object> localiser(@RequestParam String codeOuTag) {
        return service.localiser(codeOuTag);
    }

    @GetMapping("/suggestion")
    public Map<String, Object> suggerer(@RequestParam String codeOuTag) {
        return service.suggerer(codeOuTag);
    }

    @PostMapping("/ranger")
    public Map<String, Object> ranger(
            @RequestParam String codeOuTag,
            @RequestParam String matriculeAgent,
            @RequestParam(required = false) String codeBarreEtagere,
            @RequestParam(defaultValue = "false") boolean forcer) {
        return service.rangerParCodes(codeOuTag, codeBarreEtagere, matriculeAgent, forcer);
    }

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
