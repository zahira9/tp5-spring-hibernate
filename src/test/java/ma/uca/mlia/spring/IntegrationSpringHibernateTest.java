package ma.uca.mlia.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import ma.uca.mlia.spring.dao.AuteurRepository;
import ma.uca.mlia.spring.dao.LivreRepository;
import ma.uca.mlia.spring.modele.Auteur;
import ma.uca.mlia.spring.modele.Categorie;
import ma.uca.mlia.spring.modele.Livre;
import ma.uca.mlia.spring.service.BibliothequeService;

@SpringBootTest
class IntegrationSpringHibernateTest {

    @Autowired
    BibliothequeService service;

    @Autowired
    AuteurRepository auteurs;

    @Autowired
    LivreRepository livres;

    @Autowired
    TransactionTemplate tx;

    @BeforeEach
    void jeu() {
        livres.deleteAll();
        auteurs.deleteAll();
        service.creerAuteurAvecLivres("Hugo", "Victor", "FR", List.of(
                new Livre("Les Miserables", "978-2-01-000001-1",
                        new BigDecimal("89.90"), LocalDate.of(1862, 4, 3)),
                new Livre("Notre-Dame de Paris", "978-2-01-000002-2",
                        new BigDecimal("65.00"), LocalDate.of(1831, 3, 16))));
        service.creerAuteurAvecLivres("Sefrioui", "Ahmed", "MA", List.of(
                new Livre("La Boite a merveilles", "978-9954-1-0001-1",
                        new BigDecimal("45.00"), LocalDate.of(1954, 1, 1))));
    }

    @Test
    @DisplayName("Les repositories sont generes par Spring Data, sans implementation")
    void repositoriesGeneres() {
        assertThat(auteurs.count()).isEqualTo(2);
        assertThat(livres.count()).isEqualTo(3);
        assertThat(livres.findByPrixLessThanOrderByPrixAsc(new BigDecimal("80")))
                .extracting(Livre::getTitre)
                .containsExactly("La Boite a merveilles", "Notre-Dame de Paris");
    }

    @Test
    @DisplayName("Une transaction non validee est integralement annulee")
    void rollbackComplet() {
        long auteursAvant = auteurs.count();
        long livresAvant = livres.count();

        assertThatThrownBy(() -> service.creerPuisEchouer("Rollback"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Echec simule");

        assertThat(auteurs.count()).isEqualTo(auteursAvant);
        assertThat(livres.count()).isEqualTo(livresAvant);
    }

    @Test
    @DisplayName("La cascade persiste les livres avec l'auteur dans la meme transaction")
    void cascadeDansLaTransaction() {
        Auteur auteur = service.creerAuteurAvecLivres("Ben Jelloun", "Tahar", "MA", List.of(
                new Livre("La Nuit sacree", "978-2-02-000001-1",
                        new BigDecimal("59.00"), LocalDate.of(1987, 1, 1))));

        assertThat(auteur.getId()).isNotNull();
        assertThat(livres.findByAuteurNom("Ben Jelloun")).hasSize(1);
    }

    @Test
    @DisplayName("join fetch charge la collection sans LazyInitializationException")
    void chargementExpliciteDeLaCollection() {
        assertThat(service.titresDeLAuteur("Hugo"))
                .containsExactly("Les Miserables", "Notre-Dame de Paris");
    }

    @Test
    @DisplayName("Acceder a une collection LAZY hors transaction leve une exception")
    void lazyHorsTransactionEchoue() {
        Auteur detache = auteurs.findAll().stream()
                .filter(a -> a.getNom().equals("Hugo"))
                .findFirst().orElseThrow();

        assertThatThrownBy(() -> detache.getLivres().size())
                .isInstanceOf(org.hibernate.LazyInitializationException.class);
    }

    @Test
    @DisplayName("La requete de mise a jour en masse est executee dans une transaction")
    void miseAJourEnMasseTransactionnelle() {
        int lignes = service.appliquerHausse(new BigDecimal("10"));

        assertThat(lignes).isEqualTo(3);
        assertThat(livres.findById(
                livres.findByAuteurNom("Sefrioui").get(0).getId()).orElseThrow().getPrix())
                .isEqualByComparingTo("49.50");
    }

    @Test
    @DisplayName("Query derivation sur un attribut imbrique : findByAuteurNom")
    void requeteDeriveeSurAssociation() {
        assertThat(livres.findByAuteurNom("Hugo")).hasSize(2);
        assertThat(livres.findByAuteurNom("Inconnu")).isEmpty();
    }

    @Test
    @DisplayName("Le join fetch explicite ne retourne que les livres categories")
    void jointureSurCollection() {
        assertThat(service.titresAvecCategories()).isEmpty();

        tx.executeWithoutResult(statut -> {
            Categorie roman = new Categorie("Roman");
            Livre premier = livres.findAll().get(0);
            premier.ajouterCategorie(roman);
            livres.save(premier);
        });

        assertThat(service.titresAvecCategories()).hasSize(1);
    }

    @Test
    @DisplayName("countByPrixGreaterThan utilise une methode derivee avec operateur")
    void requeteDeriveeAvecComparateur() {
        assertThat(livres.countByPrixGreaterThan(new BigDecimal("60"))).isEqualTo(2);
        assertThat(livres.countByPrixGreaterThan(new BigDecimal("200"))).isZero();
    }
}
