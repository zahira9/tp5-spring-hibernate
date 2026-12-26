package ma.uca.mlia.spring.dao;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ma.uca.mlia.spring.modele.Livre;

/**
 * Repository Spring Data JPA : l'implementation est generee au demarrage a
 * partir des signatures de methodes (query derivation). Aucune classe
 * d'implementation, aucune Session a ouvrir : c'est ce que le TP 5 apporte par
 * rapport au TP 4.
 */
public interface LivreRepository extends JpaRepository<Livre, Long> {

    List<Livre> findByPrixLessThanOrderByPrixAsc(BigDecimal seuil);

    List<Livre> findByAuteurNom(String nom);

    /** Requete JPQL explicite quand la derivation deviendrait illisible. */
    @Query("select l from Livre l join fetch l.auteur where l.categories is not empty")
    List<Livre> livresAvecCategories();

    @Query("select l from Livre l left join fetch l.auteur "
            + "order by l.titre")
    List<Livre> tousAvecAuteur();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Livre l set l.prix = l.prix * :facteur")
    int augmenterTousLesPrix(@Param("facteur") BigDecimal facteur);

    long countByPrixGreaterThan(BigDecimal seuil);
}
