package tn.softsys.buanderie.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "parametres_application")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ParametreApplication {

    @Id
    @Column(length = 80)
    private String cle;

    @Column(length = 255)
    private String valeur;
}
