package tn.softsys.buanderie.service.management;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.softsys.buanderie.repository.PersonnelRepository;
import tn.softsys.buanderie.entity.Personnel;
import tn.softsys.buanderie.entity.PersonnelLingeEtape;
import tn.softsys.buanderie.repository.PersonnelLingeEtapeRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PersonnelLingeEtapeService {

    private final PersonnelLingeEtapeRepository personnelLingeEtapeRepository;
    private final PersonnelRepository personnelRepository;
    private final tn.softsys.buanderie.repository.LingeEtapeRepository lingeEtapeRepository;
    private final tn.softsys.buanderie.service.referentiel.CubixAffectationService cubixAffectation;



    public List<Personnel> getPersonnelByLingeEtapeId(Long lingeEtapeId) {

        //  Récupérer les associations depuis PostgreSQL
        List<PersonnelLingeEtape> associations =
                personnelLingeEtapeRepository
                        .findByLingeEtapeId(lingeEtapeId);

        // Récupérer uniquement les IDs des personnels
        List<Long> personnelIds = associations.stream()
                .map(PersonnelLingeEtape::getPersonnelId)
                .distinct()
                .toList();

        //  Aucun personnel affecté à cette étape
        if (personnelIds.isEmpty()) {
            return List.of();
        }

        //  Récupérer les personnels depuis SQL Server
        return personnelRepository.findByIdIn(personnelIds);
    }


    /** Tous les agents de la buanderie : ceux qui figurent dans personnel_linge_etape, avec leurs étapes. */
    @Transactional(readOnly = true)
    public List<tn.softsys.buanderie.dto.AgentBuanderieDto> getAgentsAvecEtapes() {
        List<PersonnelLingeEtape> associations = personnelLingeEtapeRepository.findAll();
        if (associations.isEmpty()) {
            return List.of();
        }

        java.util.Map<Long, tn.softsys.buanderie.entity.LingeEtape> etapes = new java.util.HashMap<>();
        lingeEtapeRepository.findAll().forEach(e -> etapes.put(e.getId(), e));

        java.util.Map<Long, List<PersonnelLingeEtape>> parAgent = new java.util.LinkedHashMap<>();
        for (PersonnelLingeEtape a : associations) {
            parAgent.computeIfAbsent(a.getPersonnelId(), k -> new java.util.ArrayList<>()).add(a);
        }

        java.util.Map<Long, Personnel> personnels = new java.util.HashMap<>();
        personnelRepository.findByIdIn(new java.util.ArrayList<>(parAgent.keySet()))
                .forEach(p -> personnels.put(p.getId(), p));

        List<tn.softsys.buanderie.dto.AgentBuanderieDto> resultat = new java.util.ArrayList<>();
        for (java.util.Map.Entry<Long, List<PersonnelLingeEtape>> entree : parAgent.entrySet()) {
            Personnel p = personnels.get(entree.getKey());
            if (p == null) {
                continue;   // ligne orpheline : l'agent n'existe plus
            }
            List<tn.softsys.buanderie.dto.AgentBuanderieDto.EtapeHabilitee> liste = entree.getValue().stream()
                    .map(a -> etapes.get(a.getLingeEtapeId()))
                    .filter(java.util.Objects::nonNull)
                    .sorted(java.util.Comparator.comparing(
                            e -> e.getOrdre() == null ? Integer.MAX_VALUE : e.getOrdre()))
                    .map(e -> tn.softsys.buanderie.dto.AgentBuanderieDto.EtapeHabilitee.builder()
                            .id(e.getId())
                            .nom(e.getNom())
                            .code(e.getCode() != null ? e.getCode().name() : null)
                            .ordre(e.getOrdre())
                            .build())
                    .toList();

            resultat.add(tn.softsys.buanderie.dto.AgentBuanderieDto.builder()
                    .id(p.getId())
                    .nom(p.getNom())
                    .prenom(p.getPrenom())
                    .matricule(p.getMatricule())
                    .codeBarre(p.getCodeBarre())
                    .actif(p.getActif())
                    .serviceAffectationId(p.getServiceAffectationId())
                    .source(p.getSource() != null ? p.getSource().name() : null)
                    .etapes(liste)
                    .build());
        }
        resultat.sort(java.util.Comparator.comparing(
                (tn.softsys.buanderie.dto.AgentBuanderieDto d) -> d.getNom() == null ? "" : d.getNom().toLowerCase()));
        return resultat;
    }

    public List<PersonnelLingeEtape> getAll() {
        return personnelLingeEtapeRepository.findAll();
    }



    public PersonnelLingeEtape getById(Long id) {

        return personnelLingeEtapeRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Association PersonnelLingeEtape introuvable avec l'id : " + id
                        )
                );
    }



    @Transactional
    public PersonnelLingeEtape create(
            PersonnelLingeEtape personnelLingeEtape
    ) {

        if (personnelLingeEtape.getPersonnelId() == null) {
            throw new RuntimeException(
                    "Le personnelId est obligatoire"
            );
        }

        if (personnelLingeEtape.getLingeEtapeId() == null) {
            throw new RuntimeException(
                    "Le lingeEtapeId est obligatoire"
            );
        }

        boolean exists =
                personnelLingeEtapeRepository
                        .existsByPersonnelIdAndLingeEtapeId(
                                personnelLingeEtape.getPersonnelId(),
                                personnelLingeEtape.getLingeEtapeId()
                        );

        if (exists) {
            throw new RuntimeException(
                    "Ce personnel est déjà affecté à cette étape"
            );
        }

        // Mode CUBIX : l'affectation est d'abord enregistrée dans CUBIX (administrateur requis)
        Personnel personnel = personnelRepository.findById(personnelLingeEtape.getPersonnelId()).orElse(null);
        tn.softsys.buanderie.entity.LingeEtape etape =
                lingeEtapeRepository.findById(personnelLingeEtape.getLingeEtapeId()).orElse(null);
        cubixAffectation.affecter(personnel, etape);

        return personnelLingeEtapeRepository.save(
                personnelLingeEtape
        );
    }



    @Transactional
    public PersonnelLingeEtape update(
            Long id,
            PersonnelLingeEtape data
    ) {

        PersonnelLingeEtape existing = getById(id);

        if (data.getPersonnelId() == null) {
            throw new RuntimeException(
                    "Le personnelId est obligatoire"
            );
        }

        if (data.getLingeEtapeId() == null) {
            throw new RuntimeException(
                    "Le lingeEtapeId est obligatoire"
            );
        }

        boolean exists =
                personnelLingeEtapeRepository
                        .existsByPersonnelIdAndLingeEtapeId(
                                data.getPersonnelId(),
                                data.getLingeEtapeId()
                        );

        // Si l'association trouvée est différente de celle
        // que nous sommes en train de modifier
        if (exists &&
                (!existing.getPersonnelId()
                        .equals(data.getPersonnelId())
                        ||
                        !existing.getLingeEtapeId()
                                .equals(data.getLingeEtapeId()))) {

            throw new RuntimeException(
                    "Cette association existe déjà"
            );
        }

        existing.setPersonnelId(data.getPersonnelId());
        existing.setLingeEtapeId(data.getLingeEtapeId());

        return personnelLingeEtapeRepository.save(existing);
    }



    @Transactional
    public void delete(Long id) {

        if (!personnelLingeEtapeRepository.existsById(id)) {
            throw new RuntimeException(
                    "Association introuvable avec l'id : " + id
            );
        }

        personnelLingeEtapeRepository.deleteById(id);
    }


    public boolean exists(
            Long personnelId,
            Long lingeEtapeId
    ) {

        return personnelLingeEtapeRepository
                .existsByPersonnelIdAndLingeEtapeId(
                        personnelId,
                        lingeEtapeId
                );
    }
}