package tn.softsys.buanderie.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.entity.enums.CategLinge;
import tn.softsys.buanderie.entity.enums.EtatLinge;
import tn.softsys.buanderie.entity.enums.SourceDonnee;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface LingeRepository extends JpaRepository<Linge, Long>, JpaSpecificationExecutor<Linge> {

    Optional<Linge> findByCodeBarre(String codeBarre);
    List<Linge>     findByBacId(Long bacId);
    List<Linge>     findByCycleLavageId(Long cycleLavageId);
    List<Linge>     findByEtat(EtatLinge etat);
    boolean         existsByCodeBarre(String codeBarre);
    List<Linge>     findByBac_Code(String code);
    Linge           findByRfidTag(String tag);
    long            countByCouleurId(Long couleurId);
    boolean         existsByRfidTag(String codeRfid);
    List<Linge>     findByRfidTagIn(List<String> rfidTags);
    List<Linge> findByEmplacement_Id(Long arsenalId);

    @Query("SELECT l FROM Linge l WHERE l.codeBarre = :code OR l.rfidTag = :code")
    Optional<Linge> findByBarcodeOrRfid(@Param("code") String code);

    // ── Collecte chambre : linges LIVRE liés à des lits SQL Server ──────────
    List<Linge> findByLitIdInAndEtat(List<Long> litIds, EtatLinge etat);

    // ── Collecte service : linges LIVRE d'un service ────────────────────────
    List<Linge> findByServiceIdAndEtat(Long serviceId, EtatLinge etat);

    List<Linge> findByChambreIdAndEtat(Long chambreId, EtatLinge etat);

    long countByEtatAndLitIdIsNotNull(EtatLinge etat);

    long countByEtatAndChambreIdIsNotNullAndLitIdIsNull(EtatLinge etat);

    // ── Collecte uniforme : linges LIVRE d'un porteur ───────────────────────
    List<Linge> findByPorteurIdAndEtat(Long porteurId, EtatLinge etat);

    // ── Distribution → affectation au lit : linges LIVRE sans lit assigné ───
    List<Linge> findByEtatAndLitIdIsNull(EtatLinge etat);

    // ── Distribution : linges STOCKE d'un service ───────────────────────────
    List<Linge> findByServiceIdAndEtatOrderByCategorie(Long serviceId, EtatLinge etat);
    long countByServiceIdAndCategorieAndEtat(
            Long serviceId,
            CategLinge categorie,
            EtatLinge etat
    );
    long countByEtat(EtatLinge etat);

    List<Linge> findBySource(SourceDonnee source);

    List<Linge> findBySourceAndIdExterneIn(SourceDonnee source, Collection<String> idsExternes);

    List<Linge> findByCodeBarreIn(Collection<String> codesBarres);

    @Query("SELECT l.idExterne FROM Linge l WHERE l.source = :source AND l.idExterne IS NOT NULL")
    List<String> findIdsExternes(@Param("source") SourceDonnee source);

    long countByCategorieAndEtat(
            CategLinge categorie,
            EtatLinge etat
    );


    long countByEtagereIdAndEtat(Long etagereId, EtatLinge etat);

    List<Linge> findByEtagereIdAndEtatOrderByCategorieAscCodeBarreAsc(Long etagereId, EtatLinge etat);
}
