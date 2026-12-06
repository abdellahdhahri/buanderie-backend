package tn.softsys.buanderie.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.softsys.buanderie.entity.ModeleLit;

public interface ModeleLitRepository extends JpaRepository<ModeleLit, Long> {
    List<ModeleLit> findAllByOrderByNomAsc();
    List<ModeleLit> findByActifTrueOrderByNomAsc();
    Optional<ModeleLit> findByNomIgnoreCase(String nom);
}
