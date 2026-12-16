package tn.softsys.buanderie.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.entity.enums.EtatLinge;

public interface LingeVueRepository extends JpaRepository<Linge, Long> {

    @Query("SELECT l FROM Linge l WHERE l.etat = :etat AND l.litId IS NOT NULL")
    List<Linge> findPosesSurLits(@Param("etat") EtatLinge etat);
}
