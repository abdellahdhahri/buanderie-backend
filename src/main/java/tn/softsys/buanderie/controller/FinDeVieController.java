package tn.softsys.buanderie.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.*;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.service.management.FinDeVieService;

@RestController
@RequestMapping("/api/fin-de-vie")
@RequiredArgsConstructor
public class FinDeVieController {

    private final FinDeVieService service;

    @GetMapping("/parametres")
    public Map<String, Object> lire() {
        return service.lire();
    }

    @PutMapping("/parametres")
    public Map<String, Object> enregistrer(@RequestBody Map<String, Object> corps) {
        Object seuil = corps.get("seuilPourcent");
        return service.enregistrer(
                corps.get("mode") == null ? null : String.valueOf(corps.get("mode")),
                seuil == null ? null : Integer.valueOf(String.valueOf(seuil)));
    }
}
