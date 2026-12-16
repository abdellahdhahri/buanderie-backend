package tn.softsys.buanderie.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.service.Process.VueLitsService;

@RestController
@RequestMapping("/api/distribution/lits")
@RequiredArgsConstructor
public class VueLitsController {

    private final VueLitsService service;


    @GetMapping
    public Map<String, Object> vue(
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) Long chambreId,
            @RequestParam(required = false) Boolean occupe,
            @RequestParam(required = false) Boolean vide,
            @RequestParam(required = false) Boolean infecte,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean detail,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return service.vue(serviceId, chambreId, occupe, vide, infecte, q, detail, page, size);
    }
}
