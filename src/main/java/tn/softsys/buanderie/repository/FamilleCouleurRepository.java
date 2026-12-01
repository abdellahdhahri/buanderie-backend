package tn.softsys.buanderie.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.softsys.buanderie.entity.FamilleCouleur;

public interface FamilleCouleurRepository extends JpaRepository<FamilleCouleur, Long> {
    List<FamilleCouleur> findAllByOrderByNomAsc();
    List<FamilleCouleur> findByActifTrueOrderByNomAsc();
    Optional<FamilleCouleur> findByNomIgnoreCase(String nom);
}
