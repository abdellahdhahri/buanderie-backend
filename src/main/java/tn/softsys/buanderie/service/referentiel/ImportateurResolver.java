package tn.softsys.buanderie.service.referentiel;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.repository.PersonnelRepository;
import tn.softsys.buanderie.security.CubixTokenStore;

@Component
@RequiredArgsConstructor
public class ImportateurResolver {

    public record Importateur(Long id, String nom) { }

    private final PersonnelRepository personnelRepository;
    private final CubixTokenStore cubixTokens;

    public Importateur resoudre(Long personnelId, String personnelNom) {
        String nom = personnelNom;
        if (personnelId != null) {
            // personnelId = identifiant CUBIX du personnel (id_externe), pas l'id de la table interne
            var p = personnelRepository
                    .findBySourceAndIdExterne(tn.softsys.buanderie.entity.enums.SourceDonnee.EXTERNE, String.valueOf(personnelId))
                    .orElse(null);
            if (p != null) {
                nom = p.getNomPrenom();
            }
        }
        if (nom == null || nom.isBlank()) {
            nom = cubixTokens.loginCourant();
        }
        return new Importateur(personnelId, nom);
    }
}
