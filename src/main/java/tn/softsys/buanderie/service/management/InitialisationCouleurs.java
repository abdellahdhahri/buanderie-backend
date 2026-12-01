package tn.softsys.buanderie.service.management;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class InitialisationCouleurs {

    private final CouleurLingeService couleurService;

    @EventListener(ApplicationReadyEvent.class)
    public void initialiser() {
        try {
            couleurService.initialiserPalette();
        } catch (Exception e) {
            log.error("Initialisation de la palette de couleurs échouée : {}", e.getMessage(), e);
        }
    }
}
