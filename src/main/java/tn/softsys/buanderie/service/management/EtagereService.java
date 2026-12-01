package tn.softsys.buanderie.service.management;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.Etagere;
import tn.softsys.buanderie.entity.HistoriqueLinge;
import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.entity.Personnel;
import tn.softsys.buanderie.entity.ServiceEntity;
import tn.softsys.buanderie.entity.enums.CategLinge;
import tn.softsys.buanderie.entity.enums.EtatLinge;
import tn.softsys.buanderie.entity.enums.TypeOperation;
import tn.softsys.buanderie.exception.BusinessException;
import tn.softsys.buanderie.exception.ResourceNotFoundException;
import tn.softsys.buanderie.repository.EtagereRepository;
import tn.softsys.buanderie.repository.HistoriqueLingeRepository;
import tn.softsys.buanderie.repository.LingeRepository;
import tn.softsys.buanderie.repository.PersonnelRepository;
import tn.softsys.buanderie.repository.ServiceRepository;

/** Stockage temporaire en buanderie : étagères par service, rangement des linges pliés. */
@Service
@RequiredArgsConstructor
public class EtagereService {

    private final EtagereRepository etagereRepository;
    private final LingeRepository lingeRepository;
    private final ServiceRepository serviceRepository;
    private final PersonnelRepository personnelRepository;
    private final HistoriqueLingeRepository historiqueRepository;

    // ───────────── CRUD ─────────────

    @Transactional
    public Etagere creer(Etagere e) {
        valider(e, null);
        e.setId(null);
        e.setCodeBarre(codeBarreLibre());
        if (e.getActif() == null) e.setActif(true);
        if (e.getUniformes() == null) e.setUniformes(false);
        if (e.getHorsService() == null) e.setHorsService(false);
        return etagereRepository.save(e);
    }

    @Transactional
    public Etagere modifier(Long id, Etagere e) {
        Etagere existante = trouver(id);
        valider(e, existante);
        long occupation = occupation(existante);
        if (e.getCapacite() != null && e.getCapacite() < occupation) {
            throw new BusinessException("Capacité inférieure au contenu actuel (" + occupation + " linges).");
        }
        existante.setCode(e.getCode().trim());
        existante.setDescription(e.getDescription());
        boolean special = Boolean.TRUE.equals(e.getUniformes()) || Boolean.TRUE.equals(e.getHorsService());
        existante.setServiceId(special ? null : e.getServiceId());
        existante.setUniformes(Boolean.TRUE.equals(e.getUniformes()));
        existante.setHorsService(Boolean.TRUE.equals(e.getHorsService()));
        existante.setCapacite(e.getCapacite());
        if (e.getActif() != null) existante.setActif(e.getActif());
        return etagereRepository.save(existante);
    }

    @Transactional
    public void supprimer(Long id) {
        Etagere e = trouver(id);
        if (occupation(e) > 0) {
            throw new BusinessException("Étagère non vide : videz-la avant de la supprimer.");
        }
        etagereRepository.delete(e);
    }

    private void valider(Etagere e, Etagere existante) {
        if (e.getCode() == null || e.getCode().isBlank()) {
            throw new BusinessException("Code de l'étagère obligatoire.");
        }
        boolean uniformes = Boolean.TRUE.equals(e.getUniformes());
        boolean horsService = Boolean.TRUE.equals(e.getHorsService());
        if (uniformes && horsService) {
            throw new BusinessException("Une étagère ne peut pas être à la fois « uniformes » et « hors service ».");
        }
        if (!uniformes && !horsService) {
            if (e.getServiceId() == null) {
                throw new BusinessException("Service obligatoire (sauf étagère d'uniformes ou hors service).");
            }
            serviceRepository.findById(e.getServiceId())
                    .orElseThrow(() -> new BusinessException("Service introuvable : " + e.getServiceId()));
            boolean doublon = etagereRepository.existsByServiceIdAndCodeIgnoreCase(e.getServiceId(), e.getCode().trim());
            boolean memeEtagere = existante != null && Objects.equals(existante.getServiceId(), e.getServiceId())
                    && existante.getCode().equalsIgnoreCase(e.getCode().trim());
            if (doublon && !memeEtagere) {
                throw new BusinessException("Ce code d'étagère existe déjà pour ce service.");
            }
        }
        if (e.getCapacite() != null && e.getCapacite() < 1) {
            throw new BusinessException("La capacité doit être supérieure à 0.");
        }
    }

    private String codeBarreLibre() {
        for (int i = 0; i < 10; i++) {
            String c = "ETG" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase();
            if (!etagereRepository.existsByCodeBarre(c)) return c;
        }
        throw new BusinessException("Impossible de générer un code-barres unique.");
    }

    // ───────────── Consultation / recherche ─────────────

    /** Liste filtrée : service, actif, recherche libre (code, code-barres, service), statut (VIDE, DISPONIBLE, PLEINE). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> rechercher(Long serviceId, Boolean actif, String q, String statut) {
        String recherche = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> res = new ArrayList<>();
        for (Etagere e : etagereRepository.findAll()) {
            if (serviceId != null && !serviceId.equals(e.getServiceId())) continue;
            if (actif != null && !actif.equals(e.getActif())) continue;
            String nomService = nomService(e.getServiceId());
            if (!recherche.isEmpty()) {
                String texte = (nz(e.getCode()) + " " + nz(e.getCodeBarre()) + " " + nz(nomService) + " "
                        + nz(e.getDescription())).toLowerCase(Locale.ROOT);
                if (!texte.contains(recherche)) continue;
            }
            Map<String, Object> m = resume(e, nomService);
            if (statut != null && !statut.isBlank() && !statut.equalsIgnoreCase((String) m.get("statut"))) continue;
            res.add(m);
        }
        res.sort((a, b) -> String.valueOf(a.get("service")).compareToIgnoreCase(String.valueOf(b.get("service")))
                != 0 ? String.valueOf(a.get("service")).compareToIgnoreCase(String.valueOf(b.get("service")))
                : String.valueOf(a.get("code")).compareToIgnoreCase(String.valueOf(b.get("code"))));
        return res;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(String idOuCode) {
        Etagere e = trouverParIdOuCode(idOuCode);
        return resume(e, nomService(e.getServiceId()));
    }

    /** Contenu d'une étagère, filtrable par catégorie et par recherche libre sur le code-barres/désignation. */
    @Transactional(readOnly = true)
    public Map<String, Object> contenu(String idOuCode, CategLinge categorie, String q) {
        Etagere e = trouverParIdOuCode(idOuCode);
        String recherche = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> lignes = new ArrayList<>();
        Map<String, Integer> parCategorie = new LinkedHashMap<>();
        for (Linge l : lingeRepository.findByEtagereIdAndEtatOrderByCategorieAscCodeBarreAsc(e.getId(), etatStocke(e))) {
            if (categorie != null && l.getCategorie() != categorie) continue;
            if (!recherche.isEmpty()
                    && !(nz(l.getCodeBarre()) + " " + nz(l.getRfidTag()) + " " + nz(l.getDesignation()))
                    .toLowerCase(Locale.ROOT).contains(recherche)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("lingeId", l.getId());
            m.put("codeBarre", l.getCodeBarre());
            m.put("designation", l.getDesignation());
            m.put("categorie", l.getCategorie() != null ? l.getCategorie().name() : null);
            lignes.add(m);
            parCategorie.merge(l.getCategorie() != null ? l.getCategorie().name() : "SANS_CATEGORIE", 1, Integer::sum);
        }
        Map<String, Object> rep = new LinkedHashMap<>(resume(e, nomService(e.getServiceId())));
        rep.put("nbAffiches", lignes.size());
        rep.put("parCategorie", parCategorie);
        rep.put("linges", lignes);
        return rep;
    }

    /** Où se trouve ce linge ? (code-barres ou RFID). */
    @Transactional(readOnly = true)
    public Map<String, Object> localiser(String codeOuTag) {
        Linge l = lingeRepository.findByCodeBarre(codeOuTag).orElse(null);
        if (l == null) l = lingeRepository.findByRfidTag(codeOuTag);
        if (l == null) throw new ResourceNotFoundException("Linge", "codeBarre/rfidTag", codeOuTag);

        Map<String, Object> rep = new LinkedHashMap<>();
        rep.put("lingeId", l.getId());
        rep.put("codeBarre", l.getCodeBarre());
        rep.put("categorie", l.getCategorie() != null ? l.getCategorie().name() : null);
        rep.put("etat", l.getEtat() != null ? l.getEtat().name() : null);
        rep.put("serviceId", l.getServiceId());
        rep.put("service", nomService(l.getServiceId()));
        boolean surEtagere = l.getEtagereId() != null
                && (l.getEtat() == EtatLinge.PLIE || l.getEtat() == EtatLinge.HORS_SERVICE);
        rep.put("surEtagere", surEtagere);
        if (surEtagere) {
            Etagere e = etagereRepository.findById(l.getEtagereId()).orElse(null);
            if (e != null) {
                rep.put("etagere", resume(e, nomService(e.getServiceId())));
            }
        }
        return rep;
    }

    /** Étagère suggérée pour un linge plié (même service, première non pleine ; uniformes → étagère d'uniformes). */
    @Transactional(readOnly = true)
    public Map<String, Object> suggerer(String codeOuTag) {
        Linge l = lingeRepository.findByCodeBarre(codeOuTag).orElse(null);
        if (l == null) l = lingeRepository.findByRfidTag(codeOuTag);
        if (l == null) throw new ResourceNotFoundException("Linge", "codeBarre/rfidTag", codeOuTag);

        List<Etagere> candidates = l.getCategorie() == CategLinge.UNIFORME
                ? etagereRepository.findByUniformesTrueAndActifTrueOrderByCodeAsc()
                : (l.getServiceId() == null ? List.<Etagere>of()
                : etagereRepository.findByServiceIdAndActifTrueOrderByCodeAsc(l.getServiceId()));

        Map<String, Object> rep = new LinkedHashMap<>();
        rep.put("lingeId", l.getId());
        rep.put("codeBarre", l.getCodeBarre());
        for (Etagere e : candidates) {
            if (Boolean.TRUE.equals(e.getUniformes()) != (l.getCategorie() == CategLinge.UNIFORME)) continue;
            if (!pleine(e)) {
                rep.put("suggestion", resume(e, nomService(e.getServiceId())));
                return rep;
            }
        }
        rep.put("suggestion", null);
        rep.put("message", candidates.isEmpty()
                ? "Aucune étagère définie pour ce service."
                : "Toutes les étagères de ce service sont pleines.");
        return rep;
    }

    // ───────────── Rangement ─────────────

    @Transactional
    public Map<String, Object> rangerParCodes(String codeOuTag, String codeBarreEtagere, String matriculeAgent, boolean forcer) {
        Personnel agent = personnelRepository.findByCodeBarre(matriculeAgent);
        if (agent == null) throw new ResourceNotFoundException("Agent", "matricule", matriculeAgent);
        Linge l = lingeRepository.findByCodeBarre(codeOuTag).orElse(null);
        if (l == null) l = lingeRepository.findByRfidTag(codeOuTag);
        if (l == null) throw new ResourceNotFoundException("Linge", "codeBarre/rfidTag", codeOuTag);

        String cible = codeBarreEtagere;
        if (cible == null || cible.isBlank()) {
            Map<String, Object> s = suggerer(codeOuTag);
            @SuppressWarnings("unchecked")
            Map<String, Object> sug = (Map<String, Object>) s.get("suggestion");
            if (sug == null) throw new BusinessException(String.valueOf(s.get("message")));
            cible = (String) sug.get("codeBarre");
        }
        ranger(l, cible, agent, forcer);
        return localiser(l.getCodeBarre());
    }

    /** Range un linge plié sur une étagère (contrôles : état PLIE, service, capacité, étagère active). */
    @Transactional
    public void ranger(Linge linge, String codeBarreEtagere, Personnel agent, boolean forcer) {
        Etagere e = etagereRepository.findByCodeBarre(codeBarreEtagere.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Étagère", "codeBarre", codeBarreEtagere));
        if (!Boolean.TRUE.equals(e.getActif())) {
            throw new BusinessException("Étagère inactive : " + e.getCode());
        }
        if (Boolean.TRUE.equals(e.getHorsService())) {
            throw new BusinessException("Étagère réservée aux linges hors service : elle se remplit via la réclamation.");
        }
        if (linge.getEtat() != EtatLinge.PLIE) {
            throw new BusinessException("Seul un linge plié peut être rangé (état actuel : " + linge.getEtat() + ").");
        }
        boolean uniforme = linge.getCategorie() == CategLinge.UNIFORME;
        if (!forcer) {
            if (uniforme != Boolean.TRUE.equals(e.getUniformes())) {
                throw new BusinessException(uniforme
                        ? "Les uniformes se rangent sur une étagère d'uniformes."
                        : "Cette étagère est réservée aux uniformes.");
            }
            if (!uniforme && !Objects.equals(linge.getServiceId(), e.getServiceId())) {
                throw new BusinessException("Mauvaise étagère : ce linge appartient à « "
                        + nomService(linge.getServiceId()) + " », l'étagère est celle de « "
                        + nomService(e.getServiceId()) + " ».");
            }
        }
        if (!Objects.equals(linge.getEtagereId(), e.getId()) && pleine(e)) {
            throw new BusinessException("Étagère pleine : " + e.getCode() + " (capacité " + e.getCapacite() + ").");
        }

        Long ancienne = linge.getEtagereId();
        linge.setEtagereId(e.getId());
        lingeRepository.save(linge);
        historiqueRepository.save(HistoriqueLinge.builder()
                .linge(linge)
                .etatAvant(EtatLinge.PLIE)
                .etatApres(EtatLinge.PLIE)
                .personnelId(agent.getId())
                .typeOperation(TypeOperation.PLIAGE)
                .dateOperation(LocalDateTime.now())
                .observations("Rangement étagère " + e.getCode() + " (" + e.getCodeBarre() + ")"
                        + (ancienne != null && !ancienne.equals(e.getId()) ? " - déplacé" : ""))
                .build());
    }

    /**
     * Range un linge en réclamation (hors service) sur une étagère « hors service ».
     * codeBarreEtagere absent = première étagère hors service disponible.
     */
    @Transactional
    public Map<String, Object> rangerHorsServiceParCodes(String codeOuTag, String codeBarreEtagere, String matriculeAgent) {
        Personnel agent = matriculeAgent == null || matriculeAgent.isBlank() ? null : personnelRepository.findByCodeBarre(matriculeAgent);
        Linge l = lingeRepository.findByCodeBarre(codeOuTag).orElse(null);
        if (l == null) l = lingeRepository.findByRfidTag(codeOuTag);
        if (l == null) throw new ResourceNotFoundException("Linge", "codeBarre/rfidTag", codeOuTag);
        if (l.getEtat() != EtatLinge.HORS_SERVICE) {
            throw new BusinessException("Seul un linge hors service peut être rangé sur une étagère hors service (état actuel : " + l.getEtat() + ").");
        }
        Etagere cible = rangerPanne(l, codeBarreEtagere, agent != null ? agent.getId() : null);
        if (cible == null) {
            throw new BusinessException("Aucune étagère hors service disponible : créez ou libérez une étagère « hors service ».");
        }
        return localiser(l.getCodeBarre());
    }

    /** Retire un linge de son étagère (sans changer son état). */
    @Transactional
    public Map<String, Object> retirer(String codeOuTag) {
        Linge l = lingeRepository.findByCodeBarre(codeOuTag).orElse(null);
        if (l == null) l = lingeRepository.findByRfidTag(codeOuTag);
        if (l == null) throw new ResourceNotFoundException("Linge", "codeBarre/rfidTag", codeOuTag);
        l.setEtagereId(null);
        lingeRepository.save(l);
        return localiser(l.getCodeBarre());
    }

    /**
     * Range un linge déclaré en panne sur une étagère « hors service ».
     * Étagère indiquée (code-barres) ou, à défaut, la première étagère hors service non pleine.
     * Retourne l'étagère utilisée, ou null si aucune étagère hors service n'est définie (la réclamation n'est jamais bloquée).
     */
    @Transactional
    public Etagere rangerPanne(Linge linge, String codeBarreEtagere, Long personnelId) {
        Etagere cible = null;
        if (codeBarreEtagere != null && !codeBarreEtagere.isBlank()) {
            cible = etagereRepository.findByCodeBarre(codeBarreEtagere.trim())
                    .orElseThrow(() -> new ResourceNotFoundException("Étagère", "codeBarre", codeBarreEtagere));
            if (!Boolean.TRUE.equals(cible.getHorsService()) || !Boolean.TRUE.equals(cible.getActif())) {
                throw new BusinessException("Cette étagère n'est pas une étagère hors service active.");
            }
            if (pleine(cible)) {
                throw new BusinessException("Étagère pleine : " + cible.getCode());
            }
        } else {
            for (Etagere e : etagereRepository.findByHorsServiceTrueAndActifTrueOrderByCodeAsc()) {
                if (!pleine(e)) {
                    cible = e;
                    break;
                }
            }
        }
        if (cible == null) {
            linge.setEtagereId(null);
            lingeRepository.save(linge);
            return null;
        }
        linge.setEtagereId(cible.getId());
        lingeRepository.save(linge);
        historiqueRepository.save(HistoriqueLinge.builder()
                .linge(linge)
                .etatAvant(EtatLinge.HORS_SERVICE)
                .etatApres(EtatLinge.HORS_SERVICE)
                .personnelId(personnelId)
                .typeOperation(TypeOperation.CHANGEMENT_ETAT_LINGE)
                .dateOperation(LocalDateTime.now())
                .observations("Stocké sur l'étagère hors service " + cible.getCode() + " (" + cible.getCodeBarre() + ")")
                .build());
        return cible;
    }

    // ───────────── Utilitaires ─────────────

    private Etagere trouver(Long id) {
        return etagereRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Étagère", "id", id));
    }

    private Etagere trouverParIdOuCode(String idOuCode) {
        if (idOuCode != null && idOuCode.matches("\\d{1,18}")) {
            return trouver(Long.valueOf(idOuCode));
        }
        return etagereRepository.findByCodeBarre(idOuCode)
                .orElseThrow(() -> new ResourceNotFoundException("Étagère", "codeBarre", idOuCode));
    }

    private EtatLinge etatStocke(Etagere e) {
        return Boolean.TRUE.equals(e.getHorsService()) ? EtatLinge.HORS_SERVICE : EtatLinge.PLIE;
    }

    private long occupation(Etagere e) {
        return lingeRepository.countByEtagereIdAndEtat(e.getId(), etatStocke(e));
    }

    private boolean pleine(Etagere e) {
        return e.getCapacite() != null && occupation(e) >= e.getCapacite();
    }

    private Map<String, Object> resume(Etagere e, String nomService) {
        long occ = occupation(e);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("code", e.getCode());
        m.put("codeBarre", e.getCodeBarre());
        m.put("description", e.getDescription());
        m.put("serviceId", e.getServiceId());
        m.put("service", Boolean.TRUE.equals(e.getHorsService()) ? "Hors service"
                : (Boolean.TRUE.equals(e.getUniformes()) ? "Uniformes" : nomService));
        m.put("uniformes", Boolean.TRUE.equals(e.getUniformes()));
        m.put("horsService", Boolean.TRUE.equals(e.getHorsService()));
        m.put("capacite", e.getCapacite());
        m.put("occupation", occ);
        m.put("actif", e.getActif());
        String statut = occ == 0 ? "VIDE"
                : (e.getCapacite() != null && occ >= e.getCapacite() ? "PLEINE" : "DISPONIBLE");
        m.put("statut", statut);
        return m;
    }

    private String nomService(Long serviceId) {
        if (serviceId == null) return null;
        return serviceRepository.findById(serviceId).map(ServiceEntity::getNom).orElse(null);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
