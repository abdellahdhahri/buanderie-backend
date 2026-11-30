package tn.softsys.buanderie.service.management;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.dto.Linge.InitialisationLingesRequest;
import tn.softsys.buanderie.entity.Chambre;
import tn.softsys.buanderie.entity.HistoriqueLinge;
import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.entity.Lit;
import tn.softsys.buanderie.entity.Personnel;
import tn.softsys.buanderie.entity.enums.EtatLinge;
import tn.softsys.buanderie.entity.enums.TypeOperation;
import tn.softsys.buanderie.exception.BusinessException;
import tn.softsys.buanderie.repository.ChambreRepository;
import tn.softsys.buanderie.repository.HistoriqueLingeRepository;
import tn.softsys.buanderie.repository.LingeRepository;
import tn.softsys.buanderie.repository.LitRepository;
import tn.softsys.buanderie.repository.PersonnelRepository;

/**
 * Initialisation des linges importés : état de départ, emplacement (STOCKE) ou lit/chambre (LIVRE).
 * Les linges déjà engagés dans un processus (lavage, collecte, bac...) sont refusés.
 */
@Service
@RequiredArgsConstructor
public class InitialisationLingeService {

    private static final Set<EtatLinge> ETATS_INITIAUX = EnumSet.of(
            EtatLinge.STOCKE, EtatLinge.LIVRE, EtatLinge.SALE, EtatLinge.LAVE,
            EtatLinge.SECHE, EtatLinge.PLIE, EtatLinge.HORS_SERVICE);

    private final LingeRepository lingeRepository;
    private final LitRepository litRepository;
    private final ChambreRepository chambreRepository;
    private final PersonnelRepository personnelRepository;
    private final HistoriqueLingeRepository historiqueRepository;

    @Transactional
    public Map<String, Object> initialiser(InitialisationLingesRequest req) {
        if (req == null || req.getLinges() == null || req.getLinges().isEmpty()) {
            throw new BusinessException("Aucun linge à initialiser.");
        }
        Personnel agent = personnelRepository.findByCodeBarre(req.getMatriculeAgent());
        if (agent == null) {
            throw new BusinessException("Agent introuvable : scannez votre badge.");
        }

        List<Map<String, Object>> traites = new ArrayList<>();
        List<Map<String, Object>> erreurs = new ArrayList<>();

        for (InitialisationLingesRequest.Element e : req.getLinges()) {
            String ref = e.getLingeId() != null ? String.valueOf(e.getLingeId()) : e.getCodeBarre();
            try {
                Map<String, Object> r = appliquer(e, agent, req.isSimulation());
                traites.add(r);
            } catch (BusinessException ex) {
                Map<String, Object> err = new LinkedHashMap<>();
                err.put("linge", ref);
                err.put("message", ex.getMessage());
                erreurs.add(err);
            }
        }

        Map<String, Object> rep = new LinkedHashMap<>();
        rep.put("simulation", req.isSimulation());
        rep.put("nbTraites", traites.size());
        rep.put("nbErreurs", erreurs.size());
        rep.put("traites", traites);
        rep.put("erreurs", erreurs);
        return rep;
    }

    private Map<String, Object> appliquer(InitialisationLingesRequest.Element e, Personnel agent, boolean simulation) {
        Linge linge = trouver(e);

        if (e.getEtat() == null || e.getEtat().isBlank()) {
            throw new BusinessException("État obligatoire.");
        }
        EtatLinge cible;
        try {
            cible = EtatLinge.valueOf(e.getEtat().trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BusinessException("État inconnu : " + e.getEtat());
        }
        if (!ETATS_INITIAUX.contains(cible)) {
            throw new BusinessException("État non autorisé à l'initialisation : " + cible);
        }
        if (linge.getBac() != null) {
            throw new BusinessException("Linge " + linge.getCodeBarre() + " déjà dans un bac : initialisation refusée.");
        }
        EtatLinge actuel = linge.getEtat();
        if (actuel != null && !EnumSet.of(EtatLinge.STOCKE, EtatLinge.LIVRE, EtatLinge.SALE, EtatLinge.LAVE,
                EtatLinge.SECHE, EtatLinge.PLIE, EtatLinge.HORS_SERVICE).contains(actuel)) {
            throw new BusinessException("Linge " + linge.getCodeBarre() + " en cours de processus (" + actuel + ").");
        }

        Long litId = null;
        Long chambreId = null;
        Long serviceId = null;
        Long emplacement = null;

        if (cible == EtatLinge.LIVRE) {
            if (e.getLitId() == null && e.getChambreId() == null) {
                throw new BusinessException("Linge livré : lit ou chambre obligatoire.");
            }
            if (e.getLitId() != null) {
                Lit lit = litRepository.findById(e.getLitId())
                        .orElseThrow(() -> new BusinessException("Lit introuvable : " + e.getLitId()));
                litId = lit.getId();
                if (lit.getChambre() != null) {
                    chambreId = lit.getChambre().getId();
                    serviceId = lit.getChambre().getServiceId();
                }
                if (e.getChambreId() != null && chambreId != null && !chambreId.equals(e.getChambreId())) {
                    throw new BusinessException("Le lit n'appartient pas à la chambre indiquée.");
                }
            } else {
                Chambre ch = chambreRepository.findById(e.getChambreId())
                        .orElseThrow(() -> new BusinessException("Chambre introuvable : " + e.getChambreId()));
                chambreId = ch.getId();
                serviceId = ch.getServiceId();
            }
        } else if (cible == EtatLinge.STOCKE) {
            emplacement = e.getArsenalEmplacementID();
            if (emplacement == null) {
                throw new BusinessException("Linge stocké : emplacement obligatoire.");
            }
        }

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("lingeId", linge.getId());
        r.put("codeBarre", linge.getCodeBarre());
        r.put("etatAvant", actuel != null ? actuel.name() : null);
        r.put("etatApres", cible.name());
        r.put("arsenalEmplacementID", emplacement);
        r.put("litId", litId);
        r.put("chambreId", chambreId);
        r.put("serviceId", serviceId);

        if (simulation) {
            return r;
        }

        linge.setEtat(cible);
        linge.setLitId(litId);
        linge.setChambreId(chambreId);
        linge.setServiceId(serviceId);
        linge.setArsenalEmplacementID(emplacement);
        linge.setEmplacement(null);
        linge.setPorteurId(null);
        linge.setPorteurNom(null);
        linge.setStatutCollecte(null);
        lingeRepository.save(linge);

        historiqueRepository.save(HistoriqueLinge.builder()
                .linge(linge)
                .etatAvant(actuel)
                .etatApres(cible)
                .personnelId(agent.getId())
                .typeOperation(TypeOperation.CHANGEMENT_ETAT_LINGE)
                .dateOperation(LocalDateTime.now())
                .observations("Initialisation"
                        + (emplacement != null ? " emplacement=" + emplacement : "")
                        + (litId != null ? " lit=" + litId : "")
                        + (chambreId != null ? " chambre=" + chambreId : ""))
                .build());
        return r;
    }

    private Linge trouver(InitialisationLingesRequest.Element e) {
        if (e.getLingeId() != null) {
            return lingeRepository.findById(e.getLingeId())
                    .orElseThrow(() -> new BusinessException("Linge introuvable : " + e.getLingeId()));
        }
        if (e.getCodeBarre() != null && !e.getCodeBarre().isBlank()) {
            return lingeRepository.findByCodeBarre(e.getCodeBarre().trim())
                    .orElseThrow(() -> new BusinessException("Linge introuvable : " + e.getCodeBarre()));
        }
        throw new BusinessException("Linge non identifié (lingeId ou codeBarre).");
    }
}
