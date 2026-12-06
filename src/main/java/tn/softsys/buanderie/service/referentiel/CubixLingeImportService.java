package tn.softsys.buanderie.service.referentiel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import com.fasterxml.jackson.databind.JsonNode;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.ConfigurationIntegration;
import tn.softsys.buanderie.entity.JournalSynchronisation;
import tn.softsys.buanderie.entity.enums.ModeSource;
import tn.softsys.buanderie.entity.enums.Referentiel;
import tn.softsys.buanderie.entity.enums.TypeAuthentification;
import tn.softsys.buanderie.entity.enums.TypeConnecteur;
import tn.softsys.buanderie.exception.BusinessException;

@Service
@RequiredArgsConstructor
public class CubixLingeImportService {

    private static final String SUFFIXE_LINGES = "/BuanderieApi/Linges";

    private final IntegrationService integrationService;
    private final ConnecteurRest connecteur;
    private final CubixMachineImportService importables;
    private final SynchronisationLingesService synchronisationLinges;
    private final CategLingeResolver categLingeResolver;
    private final ImportateurResolver importateurResolver;

    /** Immobilisations importables (les mêmes que pour les machines : Categorie = 0). */
    public JsonNode importables(String q, int page, int pageSize) {
        JsonNode reponse = importables.importables(q, page, pageSize);
        // Aperçu : catégorie que l'application proposera pour chaque désignation (ou « ignoré »)
        JsonNode items = reponse == null ? null : reponse.get("items");
        if (items != null && items.isArray()) {
            for (JsonNode item : items) {
                if (item instanceof com.fasterxml.jackson.databind.node.ObjectNode o) {
                    var resolution = categLingeResolver.analyser(item.path("designation").asText(null));
                    if (resolution.ignorer() || resolution.categorie() == null) {
                        o.putNull("categorieSuggeree");
                    } else {
                        o.put("categorieSuggeree", resolution.categorie().name());
                    }
                    o.put("ignore", resolution.ignorer());
                }
            }
        }
        return reponse;
    }

    public Map<String, Object> importer(List<Long> ids, Long personnelId, String personnelNom) {
        ConfigurationIntegration config = exigerModeCubix();

        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("Sélectionnez au moins un linge à importer.");
        }

        MultiValueMap<String, String> champs = new LinkedMultiValueMap<>();
        ids.stream().filter(i -> i != null).distinct().forEach(i -> champs.add("ids", String.valueOf(i)));

        JsonNode reponse = connecteur.ecrireFormulaire(baseApi() + "/ImporterLinges", config, champs);

        List<Object> importes = new ArrayList<>();
        List<Object> ignores = new ArrayList<>();
        JsonNode ok = reponse.get("importes");
        if (ok != null && ok.isArray()) {
            ok.forEach(n -> importes.add(n.asLong()));
        }
        JsonNode ko = reponse.get("ignores");
        if (ko != null && ko.isArray()) {
            ko.forEach(n -> {
                Map<String, Object> ligne = new LinkedHashMap<>();
                ligne.put("id", n.path("id").asLong());
                ligne.put("raison", n.path("raison").asText());
                ignores.add(ligne);
            });
        }

        Map<String, Object> resultat = new LinkedHashMap<>();
        resultat.put("importes", importes);
        resultat.put("ignores", ignores);

        var importateur = importateurResolver.resoudre(personnelId, personnelNom);

        JournalSynchronisation journal = synchronisationLinges.synchroniser("IMPORT_CUBIX", importateur.id(), importateur.nom());
        resultat.put("synchronisation", journal.getStatut());
        resultat.put("message", journal.getMessage());
        return resultat;
    }

    private ConfigurationIntegration exigerModeCubix() {
        ConfigurationIntegration config = integrationService.getConfiguration();
        if (config.getMode() != ModeSource.EXTERNE
                || config.getTypeConnecteur() != TypeConnecteur.CUBIX
                || config.getTypeAuthentification() != TypeAuthentification.CUBIX) {
            throw new BusinessException(
                    "L'import depuis CUBIX n'est disponible qu'en mode externe, connecteur CUBIX, authentification CUBIX.");
        }
        return config;
    }

    /** URL de l'API CUBIX, déduite de l'URL configurée pour les linges (sans le « /Linges » final). */
    private String baseApi() {
        String url = integrationService.urlComplete(Referentiel.LINGE);
        int fin = url.indexOf('?');
        String sansParametres = fin >= 0 ? url.substring(0, fin) : url;
        if (!sansParametres.toLowerCase().endsWith(SUFFIXE_LINGES.toLowerCase())) {
            throw new BusinessException("L'URL configurée pour les linges (" + sansParametres + ") n'est pas celle de la "
                    + "nouvelle API CUBIX : elle doit se terminer par « " + SUFFIXE_LINGES
                    + " ». Réappliquez le modèle CUBIX (POST /api/integration/modele/CUBIX).");
        }
        return sansParametres.substring(0, sansParametres.length() - "/Linges".length());
    }
}
