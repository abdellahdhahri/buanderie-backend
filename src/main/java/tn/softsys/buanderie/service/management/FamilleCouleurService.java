package tn.softsys.buanderie.service.management;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.FamilleCouleur;
import tn.softsys.buanderie.exception.BusinessException;
import tn.softsys.buanderie.repository.CouleurLingeRepository;
import tn.softsys.buanderie.repository.FamilleCouleurRepository;

@Service
@RequiredArgsConstructor
public class FamilleCouleurService {

    private final FamilleCouleurRepository repository;
    private final CouleurLingeRepository couleurRepository;

    @Transactional(readOnly = true)
    public List<FamilleCouleur> lister(boolean seulementActives) {
        return seulementActives ? repository.findByActifTrueOrderByNomAsc() : repository.findAllByOrderByNomAsc();
    }

    @Transactional
    public FamilleCouleur creer(FamilleCouleur f) {
        String nom = nomValide(f);
        if (repository.findByNomIgnoreCase(nom).isPresent()) {
            throw new BusinessException("La famille « " + nom + " » existe déjà.");
        }
        f.setId(null);
        f.setNom(nom);
        return repository.save(f);
    }

    @Transactional
    public java.util.Map<String, Object> creerAvecCouleurs(FamilleCouleur f, List<Long> couleurIds) {
        List<Long> ids = couleurIds == null ? List.of() : couleurIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        List<tn.softsys.buanderie.entity.CouleurLinge> couleurs = couleurRepository.findAllById(ids);
        if (couleurs.size() != ids.size()) {
            throw new BusinessException("Une ou plusieurs couleurs sont introuvables.");
        }
        FamilleCouleur creee = creer(f);
        couleurs.forEach(c -> c.setFamilleId(creee.getId()));
        couleurRepository.saveAll(couleurs);
        java.util.Map<String, Object> r = new java.util.LinkedHashMap<>();
        r.put("famille", creee);
        r.put("nbCouleursAffectees", couleurs.size());
        return r;
    }

    @Transactional
    public java.util.Map<String, Object> affecterCouleurs(Long familleId, List<Long> couleurIds, boolean retirerAutres) {
        FamilleCouleur f = repository.findById(familleId).orElseThrow(() -> new BusinessException("Famille introuvable."));
        List<Long> ids = couleurIds == null ? List.of() : couleurIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        List<tn.softsys.buanderie.entity.CouleurLinge> couleurs = couleurRepository.findAllById(ids);
        if (couleurs.size() != ids.size()) {
            throw new BusinessException("Une ou plusieurs couleurs sont introuvables.");
        }
        int retirees = 0;
        if (retirerAutres) {
            List<tn.softsys.buanderie.entity.CouleurLinge> autres = couleurRepository.findAll().stream()
                    .filter(c -> familleId.equals(c.getFamilleId()) && !ids.contains(c.getId()))
                    .toList();
            autres.forEach(c -> c.setFamilleId(null));
            couleurRepository.saveAll(autres);
            retirees = autres.size();
        }
        couleurs.forEach(c -> c.setFamilleId(familleId));
        couleurRepository.saveAll(couleurs);
        java.util.Map<String, Object> r = new java.util.LinkedHashMap<>();
        r.put("famille", f);
        r.put("nbCouleursAffectees", couleurs.size());
        r.put("nbCouleursRetirees", retirees);
        return r;
    }

    @Transactional
    public FamilleCouleur modifier(Long id, FamilleCouleur d) {
        FamilleCouleur f = repository.findById(id).orElseThrow(() -> new BusinessException("Famille introuvable."));
        String nom = nomValide(d);
        repository.findByNomIgnoreCase(nom).filter(x -> !x.getId().equals(id)).ifPresent(x -> {
            throw new BusinessException("La famille « " + nom + " » existe déjà.");
        });
        f.setNom(nom);
        f.setActif(d.isActif());
        return repository.save(f);
    }

    @Transactional
    public void supprimer(Long id) {
        FamilleCouleur f = repository.findById(id).orElseThrow(() -> new BusinessException("Famille introuvable."));
        long n = couleurRepository.countByFamilleId(id);
        if (n > 0) {
            throw new BusinessException("La famille « " + f.getNom() + " » est utilisée par " + n
                    + " couleur(s) : désactivez-la au lieu de la supprimer.");
        }
        repository.delete(f);
    }

    private String nomValide(FamilleCouleur f) {
        if (f == null || f.getNom() == null || f.getNom().isBlank()) {
            throw new BusinessException("Le nom de la famille est obligatoire.");
        }
        return f.getNom().trim();
    }
}
