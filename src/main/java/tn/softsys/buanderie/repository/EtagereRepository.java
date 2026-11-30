package tn.softsys.buanderie.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import tn.softsys.buanderie.entity.Etagere;

@Repository
public interface EtagereRepository extends JpaRepository<Etagere, Long> {

    Optional<Etagere> findByCodeBarre(String codeBarre);

    boolean existsByCodeBarre(String codeBarre);

    List<Etagere> findByServiceIdAndActifTrueOrderByCodeAsc(Long serviceId);

    List<Etagere> findByUniformesTrueAndActifTrueOrderByCodeAsc();

    List<Etagere> findByHorsServiceTrueAndActifTrueOrderByCodeAsc();

    boolean existsByServiceIdAndCodeIgnoreCase(Long serviceId, String code);
}
