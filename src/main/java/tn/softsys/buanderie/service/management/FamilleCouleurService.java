package tn.softsys.buanderie.service.management;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.softsys.buanderie.entity.CouleurLinge;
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

    /**
     * Affecte plusieurs couleurs à une famille en une seule fois.
     * Une couleur n'a qu'une famille : elle quitte son ancienne famille.
     * Avec retirerAutres, les couleurs de la famille qui ne sont pas dans la liste n'ont plus de famille.
     */
    @Transactional
    public Map<String, Object> affecterCouleurs(Long id, List<Long> couleurIds, boolean retirerAutres) {
        FamilleCouleur f = repository.findById(id).orElseThrow(() -> new BusinessException("Famille introuvable."));
        if (!f.isActif()) {
            throw new BusinessException("La famille « " + f.getNom() + " » est désactivée.");
        }
        List<Long> ids = couleurIds == null ? List.of() : couleurIds.stream().distinct().toList();
        List<CouleurLinge> choisies = couleurRepository.findAllById(ids);
        if (choisies.size() != ids.size()) {
            throw new BusinessException("Une ou plusieurs couleurs sont introuvables.");
        }

        int affectees = 0;
        for (CouleurLinge c : choisies) {
            if (!id.equals(c.getFamilleId())) {
                affectees++;
            }
            c.setFamilleId(id);
        }
        couleurRepository.saveAll(choisies);

        int retirees = 0;
        if (retirerAutres) {
            for (CouleurLinge c : couleurRepository.findAll()) {
                if (id.equals(c.getFamilleId()) && !ids.contains(c.getId())) {
                    c.setFamilleId(null);
                    couleurRepository.save(c);
                    retirees++;
                }
            }
        }

        Map<String, Object> resultat = new LinkedHashMap<>();
        resultat.put("familleId", id);
        resultat.put("nbCouleursDansLaFamille", ids.size());
        resultat.put("nbAffectees", affectees);
        resultat.put("nbRetirees", retirees);
        return resultat;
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
