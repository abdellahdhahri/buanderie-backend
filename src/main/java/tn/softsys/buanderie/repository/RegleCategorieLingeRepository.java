package tn.softsys.buanderie.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import tn.softsys.buanderie.entity.RegleCategorieLinge;

@Repository
public interface RegleCategorieLingeRepository extends JpaRepository<RegleCategorieLinge, Long> {
    List<RegleCategorieLinge> findByActifTrueOrderByPrioriteAscIdAsc();
    List<RegleCategorieLinge> findAllByOrderByPrioriteAscIdAsc();
}
