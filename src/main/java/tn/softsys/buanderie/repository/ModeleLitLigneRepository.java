package tn.softsys.buanderie.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.softsys.buanderie.entity.ModeleLitLigne;

public interface ModeleLitLigneRepository extends JpaRepository<ModeleLitLigne, Long> {
    List<ModeleLitLigne> findByModeleIdOrderByCategorieAsc(Long modeleId);
    void deleteByModeleId(Long modeleId);
}
