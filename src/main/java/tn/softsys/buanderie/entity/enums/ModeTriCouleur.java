package tn.softsys.buanderie.entity.enums;

/** Comportement du tri vis-à-vis de la couleur du linge. */
public enum ModeTriCouleur {
    OFF,
    /** Un linge de couleur différente est accepté mais un avertissement est renvoyé. */
    AVERTIR,
    /** Un linge de couleur différente est refusé. */
    STRICT
}
