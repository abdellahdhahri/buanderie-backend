package tn.softsys.buanderie.controller;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.*;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.service.management.TriParametreService;

@RestController
@RequestMapping("/api/tri/parametres")
@RequiredArgsConstructor
public class TriParametreController {

    private final TriParametreService service;
S
    @GetMapping
    public Map<String, Object> lire() {
        return service.lireParametres();
    }

    @PutMapping
    public Map<String, Object> enregistrer(@RequestBody ParametresRequest r) {
        return service.enregistrer(r.getCriteres(), r.getMode());
    }

    @Data
    public static class ParametresRequest {
        private List<String> criteres;
        private String mode;
    }
}
