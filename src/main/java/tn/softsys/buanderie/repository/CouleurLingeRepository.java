package tn.softsys.buanderie.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.softsys.buanderie.entity.CouleurLinge;

public interface CouleurLingeRepository extends JpaRepository<CouleurLinge, Long> {
    List<CouleurLinge> findAllByOrderByOrdreAscNomAsc();
    List<CouleurLinge> findByActifTrueOrderByOrdreAscNomAsc();
    Optional<CouleurLinge> findByCodeIgnoreCase(String code);
    long countByFamilleId(Long familleId);
}
