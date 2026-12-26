package ma.uca.mlia.spring.dao;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ma.uca.mlia.spring.modele.Auteur;

public interface AuteurRepository extends JpaRepository<Auteur, Long> {

    Optional<Auteur> findByNomAndPrenom(String nom, String prenom);

    /**
     * Chargement explicite de la collection en une seule requete : sans
     * "join fetch", acceder a getLivres() hors transaction provoque une
     * LazyInitializationException.
     */
    @Query("select distinct a from Auteur a left join fetch a.livres where a.nom = :nom")
    Optional<Auteur> findByNomAvecLivres(@Param("nom") String nom);
}
