package tn.softsys.buanderie.service.Process;

import tn.softsys.buanderie.entity.enums.GroupeLavage;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.dto.AffectationBacRequest;
import tn.softsys.buanderie.dto.BacDTO;
import tn.softsys.buanderie.entity.Bac;
import tn.softsys.buanderie.entity.HistoriqueLinge;
import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.entity.Personnel;
import tn.softsys.buanderie.entity.enums.CodeEtape;
import tn.softsys.buanderie.entity.enums.EtatBac;
import tn.softsys.buanderie.entity.enums.EtatLinge;
import tn.softsys.buanderie.entity.enums.TypeOperation;
import tn.softsys.buanderie.entity.enums.UsageBac;
import tn.softsys.buanderie.exception.BusinessException;
import tn.softsys.buanderie.exception.ResourceNotFoundException;
import tn.softsys.buanderie.repository.BacRepository;
import tn.softsys.buanderie.repository.HistoriqueLingeRepository;
import tn.softsys.buanderie.repository.LingeRepository;
import tn.softsys.buanderie.repository.PersonnelRepository;
import tn.softsys.buanderie.service.management.ParcoursService;

@Service
@RequiredArgsConstructor
@Transactional
public class TriService {

    private final LingeRepository lingeRepository;
    private final BacRepository bacRepository;
    private final HistoriqueLingeRepository historiqueLingeRepository;
    private final PersonnelRepository personnelRepository;
    private final ParcoursService parcoursService;
    private final tn.softsys.buanderie.service.management.CouleurLingeService couleurService;
    private final tn.softsys.buanderie.service.management.TriParametreService triParametres;

    @Transactional
    public BacDTO affecterAuBac(AffectationBacRequest request) {
        parcoursService.exigerActive(CodeEtape.TRI);

        Personnel agent = request.getMatriculeAgent() == null
                ? null
                : personnelRepository.findByCodeBarre(request.getMatriculeAgent());
        if (agent == null) {
            throw new BusinessException("Agent introuvable : " + request.getMatriculeAgent());
        }

        Linge linge = trouverLinge(request.getCodeOuTag());
        if (linge == null) {
            throw new ResourceNotFoundException("Linge", "codeBarre/rfidTag", request.getCodeOuTag());
        }

        Set<EtatLinge> etatsAcceptes = etatsAcceptesTri();
        if (!etatsAcceptes.contains(linge.getEtat())) {
            throw new BusinessException("Le linge doit être dans l'un des états suivants : "
                    + String.join(", ", etatsAcceptes.stream().map(Enum::name).toList())
                    + " (état actuel : " + linge.getEtat() + ").");
        }

        Bac bac = trouverBac(request.getCodeBac());
        exigerBacDeTri(bac);

        if (bac.getEtat() != EtatBac.VIDE && bac.getEtat() != EtatBac.EN_TRI) {
            throw new BusinessException("Le bac « " + bac.getCode()
                    + " » n'est pas ouvert au tri (état : " + bac.getEtat() + ").");
        }

        GroupeLavage groupeLinge = groupeDuLinge(linge);
        if (bac.getEtat() == EtatBac.VIDE) {
            bac.setGroupeLavage(groupeLinge);
        } else {
            GroupeLavage groupeBac = groupeDuBac(bac);
            if (groupeBac != groupeLinge) {
                throw new BusinessException("Ce bac contient du linge " + groupeBac
                        + " : ce linge est " + groupeLinge + ". Utilisez un autre bac.");
            }
            bac.setGroupeLavage(groupeBac);
        }
        if (!typeCompatible(bac, linge)) {
            throw new BusinessException("Le type de collecte ne correspond pas.");
        }

        // Critères de tri paramétrables (catégorie, couleur) — un linge sans valeur n'est jamais bloqué
        String avertissement = null;
        var criteres = triParametres.getCriteres();
        if (!criteres.isEmpty()) {
            boolean vide = bac.getEtat() == EtatBac.VIDE;
            java.util.List<String> ecarts = new java.util.ArrayList<>();

            if (criteres.contains(tn.softsys.buanderie.entity.enums.CritereTri.CATEGORIE)) {
                if (vide) {
                    bac.setCategorie(linge.getCategorie());
                } else if (!categorieCompatible(bac, linge)) {
                    ecarts.add("Ce bac contient des " + bac.getCategorie() + " : ce linge est "
                            + linge.getCategorie() + ".");
                } else if (bac.getCategorie() == null && linge.getCategorie() != null) {
                    bac.setCategorie(linge.getCategorie());
                }
            }
            if (criteres.contains(tn.softsys.buanderie.entity.enums.CritereTri.COULEUR)) {
                if (vide) {
                    bac.setCouleurId(linge.getCouleurId());
                } else if (!couleurService.compatibles(bac.getCouleurId(), linge.getCouleurId())) {
                    ecarts.add("Ce bac contient du linge " + couleurService.nom(bac.getCouleurId())
                            + " : ce linge est " + couleurService.nom(linge.getCouleurId()) + ".");
                } else if (bac.getCouleurId() == null && linge.getCouleurId() != null) {
                    bac.setCouleurId(linge.getCouleurId());
                }
            }
            if (!ecarts.isEmpty()) {
                String msg = String.join(" ", ecarts);
                if (triParametres.strict()) {
                    throw new BusinessException(msg + " Utilisez un autre bac.");
                }
                avertissement = msg;
            }
        }

        double poidsLinge = linge.getPoids() == null ? 0 : linge.getPoids();
        EtatLinge etatAvant = linge.getEtat();

        Bac bacSource = linge.getBac();     // bac réceptionné d'où vient le linge (peut être null)

        linge.setBac(bac);
        linge.setEtat(EtatLinge.EN_TRI);
        lingeRepository.save(linge);

        bac.setPoids((bac.getPoids() == null ? 0 : bac.getPoids()) + poidsLinge);
        bac.setEtat(EtatBac.EN_TRI);
        bacRepository.save(bac);

        historiqueLingeRepository.save(
                HistoriqueLinge.builder()
                        .linge(linge)
                        .etatAvant(etatAvant)
                        .etatApres(EtatLinge.EN_TRI)
                        .personnelId(agent.getId())
                        .typeOperation(TypeOperation.TRI)
                        .dateOperation(LocalDateTime.now())
                        .observations("Affectation au bac de tri " + bac.getCode())
                        .build());

        // Le linge quitte le bac réceptionné : quand ce bac est vide, il est libéré.
        boolean libere = false;
        int restants = 0;
        if (bacSource != null && !bacSource.getId().equals(bac.getId())) {
            restants = lingeRepository.findByBacId(bacSource.getId()).size();
            if (restants == 0 && bacSource.getEtat() == EtatBac.EN_RECEPTION) {
                bacSource.setPoids(null);
                bacSource.setPoidsBalance(null);
                bacSource.setEtat(bacSource.getUsage() == UsageBac.TRI
                        ? EtatBac.VIDE : EtatBac.EN_ATTENTE_COLLECTE);
                bacRepository.save(bacSource);
                libere = true;
            }
        }

        BacDTO dto = versDto(bac);
        dto.setAvertissement(avertissement);
        if (bacSource != null && !bacSource.getId().equals(bac.getId())) {
            dto.setBacSourceCode(bacSource.getCode());
            dto.setBacSourceRestants(restants);
            dto.setBacSourceLibere(libere);
        }
        return dto;
    }

    @Transactional(readOnly = true)
    public List<BacDTO> suggererBacs(String codeOuTag) {
        Linge linge = trouverLinge(codeOuTag);
        if (linge == null) {
            throw new ResourceNotFoundException("Linge", "codeBarre/rfidTag", codeOuTag);
        }
        if (!etatsAcceptesTri().contains(linge.getEtat())) {
            throw new BusinessException(
                    "Le linge n'est pas prêt pour le tri (état actuel : " + linge.getEtat() + ").");
        }

        GroupeLavage groupeLinge = groupeDuLinge(linge);
        return bacRepository.findByUsage(UsageBac.TRI).stream()
                .filter(b -> typeCompatible(b, linge))
                .filter(b -> b.getEtat() == EtatBac.VIDE
                        || !triParametres.strict()
                        || bacCompatible(b, linge))
                .filter(b -> b.getEtat() == EtatBac.VIDE
                        || (b.getEtat() == EtatBac.EN_TRI && groupeDuBac(b) == groupeLinge))
                .sorted(Comparator
                        .comparing((Bac b) -> b.getEtat() == EtatBac.VIDE ? 1 : 0)
                        .thenComparing(b -> b.getPoids() == null ? 0.0 : b.getPoids()))
                .map(this::versDto)
                .toList();
    }

    private boolean categorieCompatible(Bac bac, Linge linge) {
        return bac.getCategorie() == null || linge.getCategorie() == null
                || bac.getCategorie() == linge.getCategorie();
    }

    /** Compatibilité du bac avec les critères de tri actifs (catégorie, couleur). */
    private boolean bacCompatible(Bac bac, Linge linge) {
        var criteres = triParametres.getCriteres();
        if (criteres.contains(tn.softsys.buanderie.entity.enums.CritereTri.CATEGORIE)
                && !categorieCompatible(bac, linge)) {
            return false;
        }
        return !criteres.contains(tn.softsys.buanderie.entity.enums.CritereTri.COULEUR)
                || couleurService.compatibles(bac.getCouleurId(), linge.getCouleurId());
    }

    /** Bacs réceptionnés (non infectés) en attente de tri, avec le nombre de linges restants. */
    @Transactional(readOnly = true)
    public List<java.util.Map<String, Object>> bacsReceptionnes() {
        return bacRepository.findByEtat(EtatBac.EN_RECEPTION).stream()
                .filter(b -> b.getTypebac() != tn.softsys.buanderie.entity.enums.TypeBac.INFECTE)
                .map(b -> {
                    java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
                    m.put("id", b.getId());
                    m.put("code", b.getCode());
                    m.put("designation", b.getDesignation());
                    m.put("nbLingesRestants", lingeRepository.findByBacId(b.getId()).size());
                    return m;
                })
                .toList();
    }

    /** Contenu d'un bac réceptionné : les linges qui restent à trier. */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> detailBacReceptionne(String codeBac) {
        Bac bac = trouverBac(codeBac);
        List<Linge> linges = lingeRepository.findByBacId(bac.getId());
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("id", bac.getId());
        m.put("code", bac.getCode());
        m.put("etat", bac.getEtat());
        m.put("nbLingesRestants", linges.size());
        m.put("linges", linges.stream().map(l -> {
            java.util.Map<String, Object> x = new java.util.LinkedHashMap<>();
            x.put("lingeId", l.getId());
            x.put("codeBarre", l.getCodeBarre());
            x.put("designation", l.getDesignation());
            x.put("categorie", l.getCategorie());
            x.put("etat", l.getEtat());
            x.put("rfidTag", l.getRfidTag());
            x.put("poids", l.getPoids());
            x.put("groupeLavage", groupeDuLinge(l));
            x.put("couleurId", l.getCouleurId());
            x.put("couleurNom", couleurService.nom(l.getCouleurId()));
            return x;
        }).toList());
        return m;
    }

    /** Type de collecte contrôlé seulement si le bac et le linge en ont un (linges/bacs CUBIX : null). */
    private boolean typeCompatible(Bac bac, Linge linge) {
        return bac.getTypeCollecte() == null || linge.getTypeCollecte() == null
                || bac.getTypeCollecte() == linge.getTypeCollecte();
    }

    private GroupeLavage groupeDuLinge(Linge linge) {
        return linge.getGroupeLavage() != null
                ? linge.getGroupeLavage()
                : GroupeLavage.depuisDesignation(linge.getDesignation());
    }

    /** Groupe du bac : celui enregistré, sinon celui de ses linges, sinon BLANC. */
    private GroupeLavage groupeDuBac(Bac bac) {
        if (bac.getGroupeLavage() != null) return bac.getGroupeLavage();
        return lingeRepository.findByBacId(bac.getId()).stream()
                .findFirst().map(this::groupeDuLinge).orElse(GroupeLavage.BLANC);
    }

    private Set<EtatLinge> etatsAcceptesTri() {
        Set<EtatLinge> etats = new LinkedHashSet<>(parcoursService.etatsAcceptes(CodeEtape.TRI));
        if (etats.isEmpty()) {
            etats.add(EtatLinge.RECEPTION);
        }
        return etats;
    }

    private Linge trouverLinge(String codeOuTag) {
        if (codeOuTag == null || codeOuTag.isBlank()) {
            return null;
        }
        String code = codeOuTag.trim();
        Linge linge = lingeRepository.findByCodeBarre(code).orElse(null);
        return linge != null ? linge : lingeRepository.findByRfidTag(code);
    }

    private Bac trouverBac(String codeBac) {
        if (codeBac == null || codeBac.isBlank()) {
            throw new BusinessException("Le code du bac est obligatoire.");
        }
        String code = codeBac.trim();
        return bacRepository.findByCode(code)
                .or(() -> bacRepository.findByRfidTag(code))
                .orElseThrow(() -> new ResourceNotFoundException("Bac", "code", code));
    }

    private void exigerBacDeTri(Bac bac) {
        if (bac.getUsage() != UsageBac.TRI) {
            throw new BusinessException("Le bac « " + bac.getCode()
                    + " » n'est pas un bac de tri (usage : " + bac.getUsage() + ").");
        }
    }

    private BacDTO versDto(Bac bac) {
        BacDTO dto = BacDTO.from(bac);
        dto.setNombreLinges(lingeRepository.findByBacId(bac.getId()).size());
        var couleur = couleurService.parId(bac.getCouleurId());
        if (couleur != null) {
            dto.setCouleurNom(couleur.getNom());
            dto.setCouleurHex(couleur.getHex());
        }
        return dto;
    }
}
