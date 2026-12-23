package tn.softsys.buanderie.service.management;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tn.softsys.buanderie.entity.Arsenal;
import tn.softsys.buanderie.entity.Linge;
import tn.softsys.buanderie.repository.ArsenalRepository;
import tn.softsys.buanderie.repository.LingeRepository;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ArsenalService {

    private final ArsenalRepository arsenalRepository;
    private final LingeRepository lingeRepository;


    public List<Arsenal> findAll() {
        return arsenalRepository.findAll();
    }


    public Arsenal findById(Long id) {
        return arsenalRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Arsenal introuvable avec l'id : " + id)
                );
    }


    public Arsenal save(Arsenal arsenal) {
        return arsenalRepository.save(arsenal);
    }



    public List<Linge> getLingesByArsenalId(Long arsenalId) {

        if (!arsenalRepository.existsById(arsenalId)) {
            throw new RuntimeException(
                    "Arsenal introuvable avec l'id : " + arsenalId
            );
        }

        return lingeRepository.findByEmplacement_Id(arsenalId);
    }

    public Arsenal update(Long id, Arsenal arsenalDetails) {

        Arsenal arsenal = arsenalRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Arsenal introuvable avec l'id : " + id)
                );

        boolean importe = arsenal.getSource() == tn.softsys.buanderie.entity.enums.SourceDonnee.EXTERNE;
        if (!importe && arsenalDetails.getNom() != null && !arsenalDetails.getNom().isBlank()) {
            arsenal.setNom(arsenalDetails.getNom().trim());
        }
        if (arsenalDetails.getServiceId() != null) {
            arsenal.setServiceId(arsenalDetails.getServiceId());
        }



        return arsenalRepository.save(arsenal);
    }
    public void delete(Long id) {

        Arsenal arsenal = arsenalRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Arsenal introuvable avec l'id : " + id
                        )
                );

        arsenalRepository.delete(arsenal);
    }
    public Optional<Arsenal> getBycode(String code){
        return arsenalRepository.findByCode(code);
    }
}