package tn.softsys.buanderie.service;

import tn.softsys.buanderie.service.referentiel.CubixClient;

import tn.softsys.buanderie.security.CubixTokenStore;

import tn.softsys.buanderie.exception.BusinessException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import tn.softsys.buanderie.dto.LoginResponseDTO;
import tn.softsys.buanderie.dto.UserDTO;
import tn.softsys.buanderie.security.JwtService;
import tn.softsys.buanderie.security.SecurityUser;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class AuthService {

    @Value("${cubix.base-url}")
    private String baseUrl;

    // Compte administrateur local (hors CUBIX) : désactivé par défaut
    @Value("${app.admin-local.enabled:false}")
    private boolean adminLocalActif;
    @Value("${app.admin-local.login:}")
    private String adminLocalLogin;
    @Value("${app.admin-local.password-hash:}")
    private String adminLocalHash;
    // Privilèges donnés au compte local (modifiable dans application.properties)
    @Value("${app.admin-local.privileges:LIG,LIG1305,LIG1501,LIG1502,LIG1503,LIG1504,LIG1601,LIG1602,LIG1603,LIG1604,LIG1605}")
    private String adminLocalPrivileges;
    private final org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder bcrypt =
            new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();

    private final RestTemplate restTemplate = new RestTemplate();

    private final JwtService jwtService;
    private final CubixClient cubixClient;
    private final CubixTokenStore cubixTokens;

    private final tn.softsys.buanderie.repository.PersonnelRepository personnelRepository;
    private final tn.softsys.buanderie.repository.PersonnelLingeEtapeRepository personnelEtapeRepository;
    private final tn.softsys.buanderie.repository.LingeEtapeRepository etapeRepository;

    public AuthService(JwtService jwtService, CubixClient cubixClient, CubixTokenStore cubixTokens,
                       tn.softsys.buanderie.repository.PersonnelRepository personnelRepository,
                       tn.softsys.buanderie.repository.PersonnelLingeEtapeRepository personnelEtapeRepository,
                       tn.softsys.buanderie.repository.LingeEtapeRepository etapeRepository) {
        this.jwtService = jwtService;
        this.cubixClient = cubixClient;
        this.cubixTokens = cubixTokens;
        this.personnelRepository = personnelRepository;
        this.personnelEtapeRepository = personnelEtapeRepository;
        this.etapeRepository = etapeRepository;
    }



    /**
     * Connexion avec un compte CUBIX : Login/Mobile donne un jeton, gardé côté serveur pour cet utilisateur
     * (il sert ensuite aux appels d'intégration). L'identité vient de Ping, les droits des étapes où la
     * personne est habilitée (Etapes). Le navigateur ne reçoit que le JWT de cette application.
     */
    public LoginResponseDTO login(String login, String password) {

        if (login == null || login.isBlank()) {
            throw new BusinessException("Login obligatoire");
        }
        if (password == null || password.isBlank()) {
            throw new BusinessException("Mot de passe obligatoire");
        }

        String identifiant = login.trim();
        if (estAdminLocal(identifiant)) {
            return loginAdminLocal(identifiant, password);
        }
        CubixClient.Connexion connexion = cubixClient.seConnecter(identifiant, password);
        return ouvrirSession(identifiant, connexion.jeton(), connexion.privileges());
    }

    /** Connexion par badge : CUBIX donne le jeton du compte lié au badge (voir Login/MobileBadge). */
    public LoginResponseDTO loginByBadge(String codeBarre) {
        return loginByBadge(codeBarre, null);
    }

    /**
     * Connexion par badge (MobileBadge : le jeton CUBIX est obtenu sans mot de passe). L'habilitation aux
     * étapes vient de nos tables internes (personnel_linge_etape) ; si etapeId est donné, l'agent doit y être
     * habilité (un administrateur l'est toujours), sinon la connexion est refusée.
     */
    public LoginResponseDTO loginByBadge(String codeBarre, Long etapeId) {
        if (codeBarre == null || codeBarre.isBlank()) {
            throw new BusinessException("Code barre obligatoire");
        }
        CubixClient.ConnexionBadge connexion = cubixClient.seConnecterParBadge(codeBarre);
        String jeton = connexion.jeton();
        CubixClient.Identite identite = cubixClient.ping(jeton);

        boolean admin = identite.administrateur();
        // connexion par badge : l'accès se décide par l'habilitation d'étape (nos tables), pas par les privilèges LIG
        List<String> privileges = connexion.privileges() == null ? new ArrayList<>() : connexion.privileges();

        tn.softsys.buanderie.entity.Personnel agent = personnelRepository.findByCodeBarre(codeBarre.trim());
        if (agent == null) {
            throw new BusinessException("Agent introuvable dans l'application pour ce badge : " + codeBarre.trim());
        }
        if (Boolean.FALSE.equals(agent.getActif())) {
            throw new BusinessException("Cet agent est inactif.");
        }

        List<tn.softsys.buanderie.entity.LingeEtape> etapes = etapeRepository.findAllByOrderByOrdreAsc();
        List<tn.softsys.buanderie.entity.LingeEtape> habilitees = new ArrayList<>();
        for (tn.softsys.buanderie.entity.LingeEtape e : etapes) {
            if (admin || personnelEtapeRepository.existsByPersonnelIdAndLingeEtapeId(agent.getId(), e.getId())) {
                habilitees.add(e);
            }
        }

        if (etapeId != null && habilitees.stream().noneMatch(e -> e.getId().equals(etapeId))) {
            String nom = etapes.stream().filter(e -> e.getId().equals(etapeId))
                    .map(tn.softsys.buanderie.entity.LingeEtape::getNom).findFirst().orElse("#" + etapeId);
            throw new BusinessException("Vous n'êtes pas habilité pour l'étape « " + nom + " ».");
        }

        List<Map<String, Object>> etapesDto = new ArrayList<>();
        for (tn.softsys.buanderie.entity.LingeEtape e : habilitees) {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id", e.getId());
            m.put("nom", e.getNom());
            m.put("code", e.getCode() != null ? e.getCode().name() : null);
            etapesDto.add(m);
        }

        String identifiant = connexion.login();
        cubixTokens.enregistrer(identifiant, jeton);

        UserDTO userDTO = new UserDTO(identite.id(), identifiant, identite.nom(), identite.codeBarre(), null, null);
        SecurityUser securityUser = new SecurityUser(identifiant, admin, privileges);
        String token = jwtService.generateToken(securityUser);

        LoginResponseDTO reponse = new LoginResponseDTO(token, identifiant, admin, privileges, identite.codeBarre(), userDTO);
        reponse.setEtapes(etapesDto);
        return reponse;
    }

    private LoginResponseDTO ouvrirSession(String identifiant, String jeton, List<String> privileges) {
        CubixClient.Identite identite = cubixClient.ping(jeton);
        List<CubixClient.Etape> etapes = cubixClient.etapes(jeton);

        boolean admin = identite.administrateur();
        if (!admin && (privileges == null || privileges.isEmpty())) {
            throw new BusinessException("Votre compte n'a aucun droit d'accès au module Buanderie. "
                    + "Demandez à un administrateur de vous attribuer un privilège (LIG...).");
        }
        List<CubixClient.Etape> habilitees = etapesHabilitees(admin, identite.id(), etapes);
        List<Map<String, Object>> etapesDto = new ArrayList<>();
        for (CubixClient.Etape e : habilitees) {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id", e.id());
            m.put("nom", e.nom());
            m.put("categorie", e.categorie());
            etapesDto.add(m);
        }

        cubixTokens.enregistrer(identifiant, jeton);

        UserDTO userDTO = new UserDTO(identite.id(), identifiant, identite.nom(), identite.codeBarre(), null, null);
        SecurityUser securityUser = new SecurityUser(identifiant, admin, privileges);
        String token = jwtService.generateToken(securityUser);

        LoginResponseDTO reponse = new LoginResponseDTO(token, identifiant, admin, privileges, identite.codeBarre(), userDTO);
        reponse.setEtapes(etapesDto);
        return reponse;
    }

    private boolean estAdminLocal(String login) {
        return adminLocalActif && !adminLocalLogin.isBlank() && !adminLocalHash.isBlank()
                && adminLocalLogin.equalsIgnoreCase(login);
    }

    /** Compte administrateur local : aucun appel CUBIX, toutes les étapes internes. */
    private LoginResponseDTO loginAdminLocal(String identifiant, String password) {
        if (!bcrypt.matches(password, adminLocalHash)) {
            throw new BusinessException("Identifiants invalides");
        }
        List<Map<String, Object>> etapesDto = new ArrayList<>();
        for (tn.softsys.buanderie.entity.LingeEtape e : etapeRepository.findAllByOrderByOrdreAsc()) {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id", e.getId());
            m.put("nom", e.getNom());
            m.put("code", e.getCode() != null ? e.getCode().name() : null);
            etapesDto.add(m);
        }
        List<String> privileges = new ArrayList<>(java.util.Arrays.asList(adminLocalPrivileges.split(",")));
        UserDTO userDTO = new UserDTO(null, identifiant, "Administrateur local", null, null, null);
        String token = jwtService.generateToken(new SecurityUser(identifiant, true, privileges));
        LoginResponseDTO reponse = new LoginResponseDTO(token, identifiant, true, privileges, null, userDTO);
        reponse.setEtapes(etapesDto);
        return reponse;
    }

    public void logout(String login) {
        cubixTokens.retirer(login);
    }

    /** Étapes où la personne est habilitée (PersonnelLinge_Etape) ; un administrateur les a toutes. */
    private List<CubixClient.Etape> etapesHabilitees(boolean admin, Long personnelId, List<CubixClient.Etape> etapes) {
        List<CubixClient.Etape> res = new ArrayList<>();
        for (CubixClient.Etape e : etapes) {
            if (admin || (personnelId != null && e.personnelIds().contains(personnelId))) {
                res.add(e);
            }
        }
        return res;
    }

}