package tn.softsys.buanderie.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.dto.ModeleLitDTO;
import tn.softsys.buanderie.service.management.ModeleLitService;

@RestController
@RequestMapping("/api/modeles-lit")
@RequiredArgsConstructor
public class ModeleLitController {

    private final ModeleLitService service;

    @GetMapping
    public List<ModeleLitDTO> lister(@RequestParam(defaultValue = "false") boolean actifs) {
        return service.lister(actifs);
    }

    @GetMapping("/{id}")
    public ModeleLitDTO trouver(@PathVariable Long id) {
        return service.trouver(id);
    }

    @PostMapping
    public ResponseEntity<ModeleLitDTO> creer(@RequestBody ModeleLitDTO d) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.creer(d));
    }

    @PutMapping("/{id}")
    public ModeleLitDTO modifier(@PathVariable Long id, @RequestBody ModeleLitDTO d) {
        return service.modifier(id, d);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/affecter")
    public Map<String, Object> affecter(@RequestBody AffecterRequest r) {
        return service.affecter(r.getLitIds(), r.getChambreIds(), r.getModeleId(), r.getMatriculeAgent());
    }

    @PutMapping("/lits/{litId}/modele")
    public Map<String, Object> changerModeleDistribution(@PathVariable Long litId, @RequestBody ChangerModeleRequest r) {
        return service.changerModeleDistribution(litId, r.getModeleId(), r.getMatriculeAgent(), r.getMotif());
    }

    @GetMapping("/historique")
    public List<Map<String, Object>> historique(@RequestParam(required = false) Long litId) {
        return service.historiqueModeles(litId);
    }

    @PostMapping("/valider-distribution")
    public Map<String, Object> validerDistribution(@RequestBody ValidationRequest r) {
        return service.validerDistribution(r.getLitId(), r.getChambreId());
    }

    @GetMapping("/lits-incomplets")
    public List<Map<String, Object>> litsIncomplets(@RequestParam(required = false) Long chambreId) {
        return service.litsIncomplets(chambreId);
    }

    @GetMapping("/parametres")
    public Map<String, Object> getParametres() {
        return Map.of("mode", service.getMode(), "delaiMinutes", service.getDelaiMinutes(),
                "supplementsAutorises", service.supplementsAutorises());
    }

    @PutMapping("/parametres")
    public Map<String, Object> setParametres(@RequestBody Map<String, Object> corps) {
        if (corps.get("mode") != null) {
            service.setMode(String.valueOf(corps.get("mode")));
        }
        if (corps.get("delaiMinutes") != null) {
            service.setDelaiMinutes(Integer.valueOf(String.valueOf(corps.get("delaiMinutes"))));
        }
        if (corps.get("supplementsAutorises") != null) {
            service.setSupplementsAutorises(Boolean.parseBoolean(String.valueOf(corps.get("supplementsAutorises"))));
        }
        return Map.of("mode", service.getMode(), "delaiMinutes", service.getDelaiMinutes(),
                "supplementsAutorises", service.supplementsAutorises());
    }

    @Data
    public static class ValidationRequest {
        private Long litId;
        private Long chambreId;
    }

    @Data
    public static class AffecterRequest {
        private List<Long> litIds;
        private List<Long> chambreIds;
        private Long modeleId;
        private String matriculeAgent;
    }

    @Data
    public static class ChangerModeleRequest {
        private Long modeleId;
        private String matriculeAgent;
        private String motif;
    }
}
