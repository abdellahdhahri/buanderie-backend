package tn.softsys.buanderie.controller;
import java.util.Arrays;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.dto.Linge.AssocierRfidRequest;
import tn.softsys.buanderie.dto.Historique.HistoriqueLingeDto;
import tn.softsys.buanderie.dto.LingeDTO;
import tn.softsys.buanderie.entity.HistoriqueLinge;
import tn.softsys.buanderie.entity.enums.CategLinge;
import tn.softsys.buanderie.entity.enums.EtatLinge;
import tn.softsys.buanderie.entity.enums.Referentiel;
import tn.softsys.buanderie.exception.BusinessException;
import tn.softsys.buanderie.service.referentiel.CubixLingeImportService;
import tn.softsys.buanderie.service.referentiel.IntegrationService;
import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.service.Process.CollecteServiceService;
import tn.softsys.buanderie.service.management.LingeService;
@RestController @RequestMapping("/api/linges") @RequiredArgsConstructor
public class LingeController {
    private final LingeService lingeService;
    private final CollecteServiceService collecteService;
    private final IntegrationService integrationService;
    private final CubixLingeImportService cubixLingeImportService;
    private final tn.softsys.buanderie.service.management.InitialisationLingeService initialisationLingeService;


    // @PreAuthorize("hasAuthority('LIG1305')")
    @Operation(summary = "Récupérer les linges avec pagination et filtres")
    /** Mode CUBIX : immobilisations importables (à classer comme linges dans CUBIX). */
    @GetMapping("/lingesAimporter")
    public com.fasterxml.jackson.databind.JsonNode lingesAImporter(@RequestParam(required = false) String q,
                                                                   @RequestParam(defaultValue = "1") int page,
                                                                   @RequestParam(defaultValue = "50") int pageSize) {
        return cubixLingeImportService.importables(q, page, pageSize);
    }

    /** Mode CUBIX : importe la sélection (liste d'ids d'immobilisation) puis relit les linges. */
    @PostMapping("/import")
    public java.util.Map<String, Object> importerLinges(@RequestBody List<Long> ids,
                                                        @RequestParam(required = false) Long personnelId,
                                                        @RequestParam(required = false) String personnelNom) {
        return cubixLingeImportService.importer(ids, personnelId, personnelNom);
    }

    @GetMapping("/paged")
    public Page<LingeDTO> getLingesPaged(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String categorie,
            @RequestParam(required = false) String etat,
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) String search) {
        return lingeService.getLingesPaged(page, size, categorie, etat, serviceId, search);
    }
    @GetMapping("/categories")
    public List<String> categories() {
        return Arrays.stream(CategLinge.values()).map(Enum::name).toList();
    }

    @GetMapping public List<Linge> liste() { return lingeService.findAll(); }
    @Operation(summary = "Récupérer l historique global")

    @GetMapping("/historique/historique-global")
    public ResponseEntity<Page<HistoriqueLinge>> getHistorique(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {

        Sort sort = direction.equalsIgnoreCase("asc")
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();

        Pageable pageable = PageRequest.of(page, size, sort);
        return ResponseEntity.ok(lingeService.getHistorique(pageable));
    }
    @GetMapping("/{id}") public Linge getById(@PathVariable Long id) { return lingeService.findById(id); }
    @GetMapping("/rfid/{rfid}") public Linge getByrfid(@PathVariable String rfid) { return lingeService.getByRfidTag(rfid); }
    @GetMapping("/bac/{bacId}") public List<Linge> getByBac(@PathVariable Long bacId) { return lingeService.findByBac(bacId); }
    @GetMapping("/barcode/{code}") public Linge getByBarcode(@PathVariable String code) { return lingeService.findByCodeBarre(code); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public Linge creer(@Valid @RequestBody LingeDTO linge) {
        if (integrationService.estImporte(Referentiel.LINGE)) {
            throw new BusinessException(
                    "Les linges sont importés depuis le système externe : ajoutez-les dans le système source.");
        }
        return lingeService.creer(linge);
    }
    @Operation(summary = "Initialiser des linges après import (état, emplacement, lit/chambre) - simulation possible")
    @PostMapping("/initialiser")
    public ResponseEntity<java.util.Map<String, Object>> initialiser(
            @RequestBody tn.softsys.buanderie.dto.Linge.InitialisationLingesRequest req) {
        return ResponseEntity.ok(initialisationLingeService.initialiser(req));
    }

    @PatchMapping("/{id}/etat")
    public Linge changerEtat(@PathVariable Long id, @RequestBody ChangerEtatRequest req) {
        return lingeService.changerEtat(id, req.getEtat(), req.getMatriculeAgent(), req.getObservations());
    }

    @Operation(summary = "affecter une linge a un bac")
    @PostMapping("/{bacId}/ajouter-linge")
    public ResponseEntity<Linge> ajouterLinge(
            @PathVariable Long bacId,
            @RequestParam String codeBarre) {

        return ResponseEntity.ok(
                lingeService.affecterAuBac(codeBarre, bacId)
        );
    }
    @Operation(summary = "consulter l historique d 'une linge a partir de son code a barre ")
    @GetMapping("/historique/code/{codeBarre}")
    public List<HistoriqueLingeDto> historiqueParCodeBarre(
            @PathVariable String codeBarre) {

        return lingeService.getHistoriqueLingeByCodeBarre(codeBarre);
    }
    /*   @GetMapping("/Linge/origin/{id}")
       public Collecte getOrigin(@PathVariable Long id) {

           return lingeService.getLingeInfo(id);
       }*/
    @Operation(summary = "Récupérer les linges d'un bac")

    @GetMapping("/bacs/{codeBac}/linges")
    public List<Linge> getLingesByBac(
            @PathVariable String codeBac) {

        return lingeService.getLingesByBacCode(codeBac);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Linge> update(
            @PathVariable Long id,
            @Valid @RequestBody LingeDTO dto) {

        System.out.println("📥 Mise à jour du linge ID: " + id);
        System.out.println("   - Catégorie: " + dto.getCategorie());
        System.out.println("   - ServiceId: " + dto.getServiceId());
        System.out.println("   - PorteurId: " + dto.getPorteurId());
        System.out.println("   - Durée de vie: " + dto.getDurevie());
        System.out.println("   - État: " + dto.getEtat());

        return ResponseEntity.ok(lingeService.update(id, dto));
    }

    @PostMapping("/associer-rfid")
    public ResponseEntity<Linge> associerRfid(
            @RequestBody AssocierRfidRequest request) {

        return ResponseEntity.ok(
                lingeService.associerTagRfid(request));
    }

    @GetMapping("/linges/{id}")
    public Linge getByIdLinge( @RequestParam  Long id){
        return lingeService.GetById(id);
    }
    @Data public static class ChangerEtatRequest { private EtatLinge etat; private String matriculeAgent; private String observations; }
}
