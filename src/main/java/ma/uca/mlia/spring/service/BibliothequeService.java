package ma.uca.mlia.spring.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ma.uca.mlia.spring.dao.AuteurRepository;
import ma.uca.mlia.spring.dao.LivreRepository;
import ma.uca.mlia.spring.modele.Auteur;
import ma.uca.mlia.spring.modele.Livre;

/**
 * Service transactionnel.
 *
 * @Transactional(readOnly = true) au niveau de la classe : le fournisseur
 * JPA peut alors eviter les flush sales et basculer la connexion en lecture
 * seule. Les methodes d'ecriture surchargent l'annotation.
 */
@Service
@Transactional(readOnly = true)
public class BibliothequeService {

    private static final Logger log = LoggerFactory.getLogger(BibliothequeService.class);

    private final AuteurRepository auteurs;
    private final LivreRepository livres;

    public BibliothequeService(AuteurRepository auteurs, LivreRepository livres) {
        this.auteurs = auteurs;
        this.livres = livres;
    }

    /**
     * Ecriture atomique : si l'une des operations echoue, TOUT est annule,
     * y compris l'auteur deja insere. Ce comportement n'existait pas dans le
     * TP 4, ou chaque appel au DAO ouvrait sa propre session.
     */
    @Transactional
    public Auteur creerAuteurAvecLivres(String nom, String prenom, String nationalite,
            List<Livre> ouvrages) {
        Auteur auteur = new Auteur(nom, prenom, nationalite);
        ouvrages.forEach(auteur::ajouterLivre);
        Auteur enregistre = auteurs.save(auteur);
        log.info("Auteur {} cree avec {} livre(s)", enregistre.getId(), ouvrages.size());
        return enregistre;
    }

    public List<Livre> livresMoinsChersQue(BigDecimal seuil) {
        return livres.findByPrixLessThanOrderByPrixAsc(seuil);
    }

    public List<String> titresAvecCategories() {
        return livres.livresAvecCategories().stream().map(Livre::getTitre).toList();
    }

    /** Acces a une collection LAZY a l'intérieur de la transaction. */
    public List<String> titresDeLAuteur(String nom) {
        return auteurs.findByNomAvecLivres(nom)
                .map(a -> a.getLivres().stream().map(Livre::getTitre).sorted().toList())
                .orElse(List.of());
    }

    @Transactional
    public int appliquerHausse(BigDecimal pourcentage) {
        BigDecimal facteur = BigDecimal.ONE.add(pourcentage.movePointLeft(2));
        int lignes = livres.augmenterTousLesPrix(facteur);
        log.info("Hausse de {} % appliquee a {} livre(s)", pourcentage, lignes);
        return lignes;
    }

    /**
     * Transaction volontairement vouee a l'echec : elle insere un auteur puis
     * leve une exception. Aucun des deux effets ne doit subsister en base.
     */
    @Transactional
    public void creerPuisEchouer(String nom) {
        Auteur auteur = new Auteur(nom, "Test", "MA");
        auteur.ajouterLivre(new Livre("Ouvrage " + nom, null,
                new BigDecimal("10.00"), LocalDate.now()));
        auteurs.save(auteur);
        throw new IllegalStateException("Echec simule apres insertion");
    }

    public long compterAuteurs() {
        return auteurs.count();
    }

    public long compterLivres() {
        return livres.count();
    }
}
