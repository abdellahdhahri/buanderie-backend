package tn.softsys.buanderie.service.Process;

import tn.softsys.buanderie.service.management.ProfilExploitationService;

import tn.softsys.buanderie.entity.enums.NiveauRattachement;

import tn.softsys.buanderie.repository.ServiceRepository;
import tn.softsys.buanderie.entity.ServiceEntity;
import tn.softsys.buanderie.repository.PersonnelRepository;
import tn.softsys.buanderie.entity.Personnel;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tn.softsys.buanderie.dto.ChambreDto;
import tn.softsys.buanderie.dto.LitDto;
import tn.softsys.buanderie.service.referentiel.ChambreLitReferentielService;
import tn.softsys.buanderie.entity.enums.CodeEtape;
import tn.softsys.buanderie.service.management.ParcoursService;
import tn.softsys.buanderie.dto.Livraison.DistributionRequest;
import tn.softsys.buanderie.entity.*;
import tn.softsys.buanderie.entity.enums.*;
import tn.softsys.buanderie.exception.*;
import tn.softsys.buanderie.repository.*;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistributionService {

    private final DistributionRepository       distributionRepo;
    private final DistributionItemRepository   distributionItemRepo;
    private final DistributionLingeRepository  distributionLingeRepo;
    private final CollecteRepository           collecteRepo;
    private final CollecteLingeRepository      collecteLingeRepo;
    private final LingeRepository              lingeRepo;
    private final AgentRepository              agentRepo;
    private final HistoriqueLingeRepository    historiqueRepo;

    private final ChambreLitReferentielService chambreLitService;
    private final ParcoursService parcoursService;
    private final ProfilExploitationService profilExploitationService;
    private final ServiceRepository   serviceRepository;
    private final PersonnelRepository personnelRepository;
    private final ArsenalRepository arsenalRepository;
    private final tn.softsys.buanderie.service.management.ModeleLitService modeleLitService;
    private final tn.softsys.buanderie.repository.ParametreApplicationRepository parametreRepo;

    private static final String CLE_CHAMBRE_EN_LIT = "DISTRIB_CHAMBRE_EN_MODE_LIT";
    private static final String CLE_CHAMBRE_CATEGORIES = "DISTRIB_CHAMBRE_CATEGORIES";

    private static final String CLE_SERVICE_OBLIGATOIRE = "DISTRIB_SERVICE_OBLIGATOIRE";

    /** Un linge rattaché à un service ne peut être distribué que dans ce service (défaut : non). */
    public boolean serviceObligatoire() {
        return Boolean.parseBoolean(param(CLE_SERVICE_OBLIGATOIRE, "false"));
    }

    private void verifierService(Linge linge, Long serviceCible) {
        if (!serviceObligatoire()) return;
        Long propre = linge.getServiceId();
        if (propre != null && serviceCible != null && !propre.equals(serviceCible)) {
            String nom = serviceRepository.findById(propre)
                    .map(sv -> sv.getNom()).orElse("#" + propre);
            throw new BusinessException("Ce linge appartient au service « " + nom
                    + " » : distribution dans un autre service interdite.");
        }
    }

    private String param(String cle, String defaut) {
        return parametreRepo.findById(cle)
                .map(tn.softsys.buanderie.entity.ParametreApplication::getValeur)
                .filter(v -> v != null && !v.isBlank()).orElse(defaut);
    }

    /** Distribution au niveau chambre autorisée même en rattachement LIT ? (défaut : oui) */
    public boolean chambreEnModeLitActive() {
        return Boolean.parseBoolean(param(CLE_CHAMBRE_EN_LIT, "true"));
    }

    /** Catégories autorisées au niveau chambre en mode LIT (vide = toutes). */
    public List<String> categoriesChambre() {
        String v = param(CLE_CHAMBRE_CATEGORIES, "");
        if (v.isBlank()) return List.of();
        return Arrays.stream(v.split(",")).map(String::trim).filter(x -> !x.isEmpty())
                .map(String::toUpperCase).collect(Collectors.toList());
    }

    public Map<String, Object> getParametresChambre() {
        return Map.of("chambreEnModeLit", chambreEnModeLitActive(),
                "categories", categoriesChambre(),
                "serviceObligatoire", serviceObligatoire());
    }

    @Transactional
    public Map<String, Object> setParametresChambre(Boolean chambreEnModeLit, List<String> categories,
                                                    Boolean serviceObligatoire) {
        if (serviceObligatoire != null) sauverParam(CLE_SERVICE_OBLIGATOIRE, String.valueOf(serviceObligatoire));
        if (chambreEnModeLit != null) sauverParam(CLE_CHAMBRE_EN_LIT, String.valueOf(chambreEnModeLit));
        if (categories != null) {
            for (String c : categories) {
                try { tn.softsys.buanderie.entity.enums.CategLinge.valueOf(c.trim().toUpperCase()); }
                catch (Exception e) { throw new BusinessException("Catégorie inconnue : " + c); }
            }
            sauverParam(CLE_CHAMBRE_CATEGORIES, String.join(",", categories));
        }
        return getParametresChambre();
    }

    private void sauverParam(String cle, String valeur) {
        var p = parametreRepo.findById(cle).orElseGet(tn.softsys.buanderie.entity.ParametreApplication::new);
        p.setCle(cle);
        p.setValeur(valeur);
        parametreRepo.save(p);
    }



    public Map<String, Object> scanChambrePourDistribution(
            String codeBarre, String matriculeAgent) {

        personnelRepository.findByCodeBarre(matriculeAgent);
//                .orElseThrow(() -> new ResourceNotFoundException(
//                        "Agent", "matricule", matriculeAgent));

        ChambreDto chambre = chambreLitService.getChambreByCodeBarre(codeBarre);
        if (chambre == null) {
            throw new BusinessException("Chambre introuvable : " + codeBarre);
        }

        Set<Long> litsInfectes = chambreLitService.getIdsLitsInfectes();

        boolean parChambre = profilExploitationService.niveauRattachement() == NiveauRattachement.CHAMBRE;

        List<LitDto> lits = parChambre
                ? List.of()
                : chambreLitService.getLitsByChambre(chambre.getId());

        List<Map<String, Object>> litsDto = lits.stream().map(lit -> {
            List<Linge> poses = lingeRepo
                    .findByLitIdInAndEtat(List.of(lit.getId()), EtatLinge.LIVRE);
            boolean litVide = poses.isEmpty();
            Map<String, Object> ligne = new java.util.LinkedHashMap<>();
            ligne.put("litId",         lit.getId());
            ligne.put("codeLit",       lit.getCode() != null ? lit.getCode() : "");
            ligne.put("estInfecte",    litsInfectes.contains(lit.getId()));
            ligne.put("nbLingesPoses", poses.size());
            ligne.put("litVide",       litVide);
            ligne.put("lingesPoses",   poses.stream().map(l -> Map.<String, Object>of(
                    "lingeId",   l.getId(),
                    "codeBarre", l.getCodeBarre(),
                    "categorie", l.getCategorie().name()
            )).collect(Collectors.toList()));
            Map<String, Object> modele = modeleLitService.composition(lit.getId(), lit.getModeleLitId());
            ligne.put("modeleLit", modele);   // null si le lit n'a pas de modèle
            return ligne;
        }).collect(Collectors.toList());

        List<Linge> disponibles = lingesDisponibles().stream()
                .filter(l -> l.getChambreId() == null
                        || l.getChambreId().equals(chambre.getId()))
                .filter(l -> !serviceObligatoire() || l.getServiceId() == null
                        || chambre.getServiceId() == null
                        || l.getServiceId().equals(chambre.getServiceId()))
                .collect(Collectors.toList());

        List<Map<String, Object>> dansChambre = lingeRepo
                .findByChambreIdAndEtat(chambre.getId(), EtatLinge.LIVRE).stream()
                .filter(l -> l.getLitId() == null)
                .map(l -> Map.<String, Object>of(
                        "lingeId",   l.getId(),
                        "codeBarre", l.getCodeBarre(),
                        "categorie", l.getCategorie().name()))
                .collect(Collectors.toList());

        return Map.of(
                "chambreId",   chambre.getId(),
                "codeChambre", chambre.getCode(),
                "niveauRattachement", parChambre ? "CHAMBRE" : "LIT",
                "lingesDansChambre", dansChambre,
                "distributionChambreActive", parChambre || chambreEnModeLitActive(),
                "categoriesChambre", categoriesChambre(),
                "nbLits",      lits.size(),
                "lits",        litsDto,
                "disponibles", disponibles.stream().map(l -> Map.<String, Object>of(
                        "lingeId",   l.getId(),
                        "codeBarre", l.getCodeBarre(),
                        "categorie", l.getCategorie().name()
                )).collect(Collectors.toList())
        );
    }

    @Transactional
    public Map<String, Object> distribuerSurLit(Long chambreId,
                                                Long litId,
                                                String codeOuTag,
                                                String matriculeAgent) {
        profilExploitationService.exigerNiveau(NiveauRattachement.LIT);

        Personnel agent = personnelRepository.findByCodeBarre(matriculeAgent);
//                .orElseThrow(() -> new ResourceNotFoundException(
//                        "Agent", "matricule", matriculeAgent));

        Linge linge = findLinge(codeOuTag);

        if (!etatsDisponibles().contains(linge.getEtat()))
            throw new BusinessException(
                    "Linge non disponible — état : " + linge.getEtat()
                            + " (attendu : " + libelleEtatsDisponibles() + ")");

        if (linge.getLitId() != null)
            throw new BusinessException(
                    "Linge déjà affecté au lit " + linge.getLitId());

        modeleLitService.verifier(litId, linge);   // modèle de lit à respecter

        Long serviceId = chambreLitService.findChambreById(chambreId)
                .map(ChambreDto::getServiceId)
                .orElse(null);
        verifierService(linge, serviceId);

        EtatLinge ancien = linge.getEtat();

        linge.setLitId(litId);
        linge.setChambreId(chambreId);
        linge.setServiceId(serviceId);
        linge.setPorteurId(null);
        linge.setPorteurNom(null);
        linge.setEtat(EtatLinge.LIVRE);
        linge.setStatutCollecte(null);
        linge.setArsenalEmplacementID(null);
        linge.setEmplacement(null);
        linge.setEtagereId(null);

        lingeRepo.save(linge);

        historiqueRepo.save(HistoriqueLinge.builder()
                .linge(linge)
                .etatAvant(ancien)
                .etatApres(EtatLinge.LIVRE)
                .personnelId(agent.getId())
                .typeOperation(TypeOperation.DISTRIBUTION)
                .dateOperation(LocalDateTime.now())
                .observations("Distribué → lit=" + litId
                        + " chambre=" + chambreId
                        + " service=" + serviceId)
                .build());

        return Map.of(
                "lingeId",   linge.getId(),
                "codeBarre", linge.getCodeBarre(),
                "categorie", linge.getCategorie().name(),
                "litId",     litId,
                "chambreId", chambreId,
                "serviceId", serviceId != null ? serviceId : 0L,
                "statut",    "LIVRE"
        );
    }



    public Map<String, Object> getLingesStockePourService(Long serviceId,
                                                          String matriculeAgent) {
        // lecture : badge non requis (il est demandé à la validation)
        ServiceEntity svc =
                serviceRepository.findById(serviceId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Service", "id", serviceId));

        List<Linge> disponibles = lingesDisponibles().stream()
                .filter(l -> serviceId.equals(l.getServiceId()) || l.getServiceId() == null)
                .collect(Collectors.toList());

        List<Linge> enPlace = lingeRepo.findByServiceIdAndEtat(
                serviceId, EtatLinge.LIVRE);

        return Map.of(
                "serviceId",     serviceId,
                "serviceCode",   svc.getCode(),
                "nbDisponibles", disponibles.size(),
                "nbEnPlace",     enPlace.size(),
                "disponibles",   disponibles.stream().map(l -> Map.<String, Object>of(
                        "lingeId",   l.getId(),
                        "codeBarre", l.getCodeBarre(),
                        "categorie", l.getCategorie().name()
                )).collect(Collectors.toList()),
                "enPlace", enPlace.stream().map(l -> Map.<String, Object>of(
                        "lingeId",   l.getId(),
                        "codeBarre", l.getCodeBarre(),
                        "categorie", l.getCategorie().name()
                )).collect(Collectors.toList())
        );
    }

    @Transactional
    public Map<String, Object> distribuerAuService(Long serviceId,
                                                   String codeOuTag,
                                                   String matriculeAgent) {
        Personnel agent = personnelRepository.findByCodeBarre(matriculeAgent);
//                .orElseThrow(() -> new ResourceNotFoundException(
//                        "Agent", "matricule", matriculeAgent));

        Linge linge = findLinge(codeOuTag);

        if (!etatsDisponibles().contains(linge.getEtat()))
            throw new BusinessException(
                    "Linge non disponible — état : " + linge.getEtat());

        verifierService(linge, serviceId);

        EtatLinge ancien = linge.getEtat();

        linge.setServiceId(serviceId);
        linge.setLitId(null);
        linge.setChambreId(null);
        linge.setPorteurId(null);
        linge.setPorteurNom(null);
        linge.setEtat(EtatLinge.LIVRE);
        linge.setStatutCollecte(null);
        linge.setEmplacement(null);
        linge.setEtagereId(null);

        lingeRepo.save(linge);

        historiqueRepo.save(HistoriqueLinge.builder()
                .linge(linge)
                .etatAvant(ancien).etatApres(EtatLinge.LIVRE)
                .personnelId(agent.getId())
                .typeOperation(TypeOperation.DISTRIBUTION)
                .dateOperation(LocalDateTime.now())
                .observations("Distribué → service=" + serviceId)
                .build());

        return Map.of(
                "lingeId",   linge.getId(),
                "codeBarre", linge.getCodeBarre(),
                "categorie", linge.getCategorie().name(),
                "serviceId", serviceId,
                "statut",    "LIVRE"
        );
    }



    public Map<String, Object> getUniformesPourPersonnel(String codeBadge,
                                                         String matriculeAgent) {
        personnelRepository.findByCodeBarre(matriculeAgent);
//                .orElseThrow(() -> new ResourceNotFoundException(
//                        "Agent", "matricule", matriculeAgent));

        Personnel p = personnelRepository.findByCodeBarre(codeBadge);
        if (p == null)
            throw new BusinessException("Personnel introuvable : " + codeBadge);

        List<Linge> enPossession = lingeRepo.findByPorteurIdAndEtat(
                p.getId(), EtatLinge.LIVRE);

        List<Linge> disponibles = lingesDisponibles().stream()
                .filter(l -> CategLinge.UNIFORME == l.getCategorie()
                        && (l.getPorteurId() == null || l.getPorteurId().equals(p.getId())))
                .collect(Collectors.toList());

        return Map.of(
                "personnelId",       p.getId(),
                "personnelNom",      p.getNom() + " " + p.getPrenom(),
                "personnelFonction", p.getFonction() != null ? p.getFonction() : "",
                "nbEnPossession",    enPossession.size(),
                "nbDisponibles",     disponibles.size(),
                "enPossession", enPossession.stream().map(l -> Map.<String, Object>of(
                        "lingeId",   l.getId(),
                        "codeBarre", l.getCodeBarre(),
                        "categorie", l.getCategorie().name()
                )).collect(Collectors.toList()),
                "disponibles", disponibles.stream().map(l -> Map.<String, Object>of(
                        "lingeId",   l.getId(),
                        "codeBarre", l.getCodeBarre(),
                        "categorie", l.getCategorie().name()
                )).collect(Collectors.toList())
        );
    }

    @Transactional
    public Map<String, Object> distribuerUniforme(Long porteurId,
                                                  String porteurNom,
                                                  String codeOuTag,
                                                  String matriculeAgent) {
        Personnel agent = personnelRepository.findByCodeBarre(matriculeAgent);
//                .orElseThrow(() -> new ResourceNotFoundException(
//                        "Agent", "matricule", matriculeAgent));

        Linge linge = findLinge(codeOuTag);

        if (!etatsDisponibles().contains(linge.getEtat()))
            throw new BusinessException(
                    "Linge non disponible — état : " + linge.getEtat());

        EtatLinge ancien = linge.getEtat();

        linge.setPorteurId(porteurId);
        linge.setPorteurNom(porteurNom);
        linge.setServiceId(null);
        linge.setLitId(null);
        linge.setChambreId(null);
        linge.setEtat(EtatLinge.LIVRE);
        linge.setStatutCollecte(null);
        linge.setEmplacement(null);
        linge.setEtagereId(null);
        lingeRepo.save(linge);

        historiqueRepo.save(HistoriqueLinge.builder()
                .linge(linge)
                .etatAvant(ancien).etatApres(EtatLinge.LIVRE)
                .personnelId(agent.getId())
                .typeOperation(TypeOperation.DISTRIBUTION)
                .dateOperation(LocalDateTime.now())
                .observations("Uniforme → porteur=" + porteurId + " " + porteurNom)
                .build());

        return Map.of(
                "lingeId",    linge.getId(),
                "codeBarre",  linge.getCodeBarre(),
                "categorie",  linge.getCategorie().name(),
                "porteurId",  porteurId,
                "porteurNom", porteurNom,
                "statut",     "LIVRE"
        );
    }



    @Transactional
    public Distribution creerDistribution(DistributionRequest request) {
        Personnel agent = personnelRepository.findByCodeBarre(request.getMatriculeAgent());
//                .orElseThrow(() -> new ResourceNotFoundException(
//                        "Agent", "matricule", request.getMatriculeAgent()));

        ServiceEntity service =
                serviceRepository.findById(request.getServiceId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Service", "id", request.getServiceId()));

        Collecte collecte = collecteRepo
                .findFirstByServiceAndEtatCollecteNotOrderByDateCollecteAsc(
                        service.getId(), EtatCollecte.CLOTUREE)
                .orElseThrow(() -> new RuntimeException(
                        "Aucune collecte active pour ce service."));

        return distributionRepo.save(Distribution.builder()
                .personnelId(agent.getId())
                .serviceId(service.getId())
                .collecte(collecte)
                .dateDistribution(LocalDateTime.now())
                .build());
    }

    @Transactional
    public void scannerLinge(Long distributionId, String codeOuTag,
                             Long litId, Long chambreId) {
        Distribution dist = distributionRepo.findById(distributionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Distribution", "id", distributionId));

        Linge linge = findLinge(codeOuTag);

        if (litId != null) {
            modeleLitService.verifier(litId, linge);   // modèle de lit à respecter
        }

        // serviceId transmis depuis la distribution
        Long serviceId = dist.getServiceId();
        verifierService(linge, serviceId);

        EtatLinge ancien = linge.getEtat();

        linge.setEtat(EtatLinge.LIVRE);
        linge.setStatutCollecte(null);
        linge.setServiceId(serviceId);

        if (litId != null) {
            linge.setLitId(litId);
            linge.setChambreId(chambreId);
        }
        lingeRepo.save(linge);

        distributionLingeRepo.save(DistributionLinge.builder()
                .distribution(dist)
                .linge(linge)
                .dateScan(LocalDateTime.now())
                .build());

        historiqueRepo.save(HistoriqueLinge.builder()
                .linge(linge)
                .etatAvant(ancien).etatApres(EtatLinge.LIVRE)
                .personnelId(dist.getPersonnelId())
                .typeOperation(TypeOperation.DISTRIBUTION)
                .dateOperation(LocalDateTime.now())
                .observations("Distribution #" + distributionId
                        + " service=" + serviceId)
                .build());
    }

    public void scannerLinge(Long distributionId, String codeOuTag) {
        scannerLinge(distributionId, codeOuTag, null, null);
    }

    public Distribution getById(Long id) {
        return distributionRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Distribution", "id", id));
    }

    public List<Map<String, Object>> getComparatif(Long id) {
        Distribution dist = distributionRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Distribution", "id", id));

        List<DistributionLinge> livres = distributionLingeRepo.findByDistribution_Id(id);

        Map<String, Long> parCategorie = livres.stream()
                .filter(dl -> dl.getLinge() != null)
                .collect(Collectors.groupingBy(
                        dl -> dl.getLinge().getCategorie().name(),
                        Collectors.counting()));

        List<Map<String, Object>> result = new ArrayList<>();

        if (dist.getCollecte() != null) {
            List<CollecteLinge> collecteLinges = collecteLingeRepo
                    .findByCollecte_Id(dist.getCollecte().getId());

            Map<String, Long> collecteParCat = collecteLinges.stream()
                    .filter(cl -> cl.getLinge() != null)
                    .collect(Collectors.groupingBy(
                            cl -> cl.getLinge().getCategorie().name(),
                            Collectors.counting()));

            Set<String> toutes = new HashSet<>();
            toutes.addAll(collecteParCat.keySet());
            toutes.addAll(parCategorie.keySet());

            for (String categorie : toutes) {
                long collecte = collecteParCat.getOrDefault(categorie, 0L);
                long livre    = parCategorie.getOrDefault(categorie, 0L);
                result.add(Map.of(
                        "categorie",         categorie,
                        "quantiteCollectee", collecte,
                        "quantiteDemandee",  collecte,
                        "quantiteLivree",    livre
                ));
            }
        } else {
            parCategorie.forEach((cat, cnt) ->
                    result.add(Map.of(
                            "categorie",         cat,
                            "quantiteCollectee", 0L,
                            "quantiteDemandee",  cnt,
                            "quantiteLivree",    cnt
                    ))
            );
        }

        result.sort(Comparator.comparing(m -> (String) m.get("categorie")));
        return result;
    }



    public Map<String, Object> distribuerSurChambre(Long chambreId,
                                                    String codeOuTag,
                                                    String matriculeAgent) {
        boolean niveauLit = profilExploitationService.niveauRattachement() == NiveauRattachement.LIT;
        if (niveauLit && !chambreEnModeLitActive()) {
            throw new BusinessException(
                    "Distribution au niveau chambre non activée (rattachement LIT).");
        }

        Personnel agent = matriculeAgent == null || matriculeAgent.isBlank()
                ? null
                : personnelRepository.findByCodeBarre(matriculeAgent.trim());
        if (agent == null) {
            throw new BusinessException("Agent introuvable : " + matriculeAgent);
        }

        Linge linge = findLinge(codeOuTag);

        if (niveauLit) {
            List<String> autorisees = categoriesChambre();
            if (!autorisees.isEmpty() && (linge.getCategorie() == null
                    || !autorisees.contains(linge.getCategorie().name()))) {
                throw new BusinessException("Ce linge (" + linge.getCategorie()
                        + ") ne peut pas être distribué au niveau chambre. Autorisés : " + autorisees);
            }
        }

        if (!etatsDisponibles().contains(linge.getEtat())) {
            throw new BusinessException(
                    "Linge non disponible — état : " + linge.getEtat()
                            + " (attendu : " + libelleEtatsDisponibles() + ")");
        }

        ChambreDto chambre = chambreLitService.findChambreById(chambreId)
                .orElseThrow(() -> new BusinessException("Chambre introuvable : " + chambreId));
        Long serviceId = chambre.getServiceId();
        verifierService(linge, serviceId);

        EtatLinge ancien = linge.getEtat();

        linge.setLitId(null);
        linge.setChambreId(chambreId);
        linge.setServiceId(serviceId);
        linge.setPorteurId(null);
        linge.setPorteurNom(null);
        linge.setEtat(EtatLinge.LIVRE);
        linge.setStatutCollecte(null);
        linge.setArsenalEmplacementID(null);
        linge.setEmplacement(null);
        linge.setEtagereId(null);

        lingeRepo.save(linge);

        historiqueRepo.save(HistoriqueLinge.builder()
                .linge(linge)
                .etatAvant(ancien)
                .etatApres(EtatLinge.LIVRE)
                .personnelId(agent.getId())
                .typeOperation(TypeOperation.DISTRIBUTION)
                .dateOperation(LocalDateTime.now())
                .observations("Distribué → chambre=" + chambreId + " service=" + serviceId)
                .build());

        return Map.of(
                "lingeId",   linge.getId(),
                "codeBarre", linge.getCodeBarre(),
                "categorie", linge.getCategorie().name(),
                "chambreId", chambreId,
                "serviceId", serviceId != null ? serviceId : 0L,
                "statut",    "LIVRE"
        );
    }

    @Transactional
    public Map<String, Object> retirerLinge(String codeOuTag, String matriculeAgent) {
        Personnel agent = matriculeAgent == null || matriculeAgent.isBlank()
                ? null
                : personnelRepository.findByCodeBarre(matriculeAgent.trim());
        if (agent == null) {
            throw new BusinessException("Agent introuvable : " + matriculeAgent);
        }

        Linge linge = findLinge(codeOuTag);

        if (linge.getEtat() != EtatLinge.LIVRE) {
            throw new BusinessException(
                    "Seul un linge livré peut être retiré d'un lit ou d'une chambre (état actuel : "
                            + linge.getEtat() + ").");
        }

        Long ancienLit = linge.getLitId();
        Long ancienneChambre = linge.getChambreId();
        if (ancienLit == null && ancienneChambre == null) {
            throw new BusinessException("Ce linge n'est affecté à aucun lit ni à aucune chambre.");
        }

        EtatLinge etatPrecedent = EtatLinge.LIVRE;
        for (HistoriqueLinge h : historiqueRepo.findByLingeIdOrderByDateOperationDesc(linge.getId())) {
            if (h.getTypeOperation() == TypeOperation.DISTRIBUTION) {
                if (h.getEtatAvant() != null) {
                    etatPrecedent = h.getEtatAvant();
                }
                break;
            }
        }
        boolean distributionAnnulee = etatPrecedent != EtatLinge.LIVRE;

        linge.setLitId(null);
        linge.setChambreId(null);

        if (distributionAnnulee) {
            linge.setEtat(etatPrecedent);
            linge.setStatutCollecte(null);
            if (etatPrecedent == EtatLinge.STOCKE && linge.getServiceId() != null) {
                try {
                    linge.setEmplacement(arsenalRepository.findByServiceId(linge.getServiceId()));
                } catch (org.springframework.dao.IncorrectResultSizeDataAccessException e) {
                    linge.setEmplacement(null);
                    linge.setEtagereId(null);
                }
            }
        }
        lingeRepo.save(linge);

        historiqueRepo.save(HistoriqueLinge.builder()
                .linge(linge)
                .etatAvant(EtatLinge.LIVRE)
                .etatApres(linge.getEtat())
                .personnelId(agent.getId())
                .typeOperation(TypeOperation.CHANGEMENT_ETAT_LINGE)
                .dateOperation(LocalDateTime.now())
                .observations("Retiré"
                        + (ancienLit != null ? " du lit " + ancienLit : "")
                        + (ancienneChambre != null ? " de la chambre " + ancienneChambre : "")
                        + (distributionAnnulee
                        ? " : distribution annulée, retour à l'état " + etatPrecedent
                        : " : affectation annulée"))
                .build());

        Map<String, Object> reponse = new LinkedHashMap<>();
        reponse.put("lingeId", linge.getId());
        reponse.put("codeBarre", linge.getCodeBarre());
        reponse.put("categorie", linge.getCategorie().name());
        reponse.put("ancienLitId", ancienLit);
        reponse.put("ancienneChambreId", ancienneChambre);
        reponse.put("origine", distributionAnnulee ? "DISTRIBUTION" : "AFFECTATION");
        reponse.put("statut", linge.getEtat().name());
        return reponse;
    }

    private Set<EtatLinge> etatsDisponibles() {
        Set<EtatLinge> etats = parcoursService.etatsAcceptes(CodeEtape.DISTRIBUTION);
        return etats.isEmpty() ? Set.of(EtatLinge.STOCKE) : etats;
    }

    private String libelleEtatsDisponibles() {
        return String.join(", ", etatsDisponibles().stream().map(Enum::name).toList());
    }

    private List<Linge> lingesDisponibles() {
        List<Linge> resultat = new ArrayList<>();
        for (EtatLinge etat : etatsDisponibles()) {
            resultat.addAll(lingeRepo.findByEtat(etat));
        }
        return resultat;
    }

    private Linge findLinge(String code) {
        return lingeRepo.findByCodeBarre(code)
                .or(() -> lingeRepo.findByBarcodeOrRfid(code))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Linge", "code", code));
    }
}