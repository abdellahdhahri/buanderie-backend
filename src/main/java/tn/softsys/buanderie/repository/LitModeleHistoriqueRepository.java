package tn.softsys.buanderie.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import tn.softsys.buanderie.entity.LitModeleHistorique;

public interface LitModeleHistoriqueRepository extends JpaRepository<LitModeleHistorique, Long> {

    List<LitModeleHistorique> findByLitIdOrderByDateOperationDesc(Long litId);

    List<LitModeleHistorique> findTop50ByOrderByDateOperationDesc();
}
