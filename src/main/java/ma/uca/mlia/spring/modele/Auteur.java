package ma.uca.mlia.spring.modele;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/**
 * Cote "un" d'une association bidirectionnelle : un auteur a plusieurs livres.
 *
 * LAZY sur la collection : les livres ne sont pas charges avec l'auteur. C'est
 * le comportement par defaut de JPA pour @OneToMany ; il est ecrit ici pour
 * rendre le choix explicite et mesurable dans les tests (compteur de requetes).
 */
@Entity
@Table(name = "auteur")
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
public class Auteur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String nom;

    @Column(nullable = false, length = 80)
    private String prenom;

    @Column(length = 2)
    private String nationalite;

    @OneToMany(mappedBy = "auteur", cascade = CascadeType.ALL, orphanRemoval = true,
            fetch = FetchType.LAZY)
    private List<Livre> livres = new ArrayList<>();

    protected Auteur() {
    }

    public Auteur(String nom, String prenom, String nationalite) {
        this.nom = nom;
        this.prenom = prenom;
        this.nationalite = nationalite;
    }

    /**
     * Maintient les deux cotes de l'association : sans le setAuteur, la cle
     * etrangere resterait nulle en base (piege classique du cote proprietaire).
     */
    public void ajouterLivre(Livre livre) {
        livres.add(livre);
        livre.setAuteur(this);
    }

    public void retirerLivre(Livre livre) {
        livres.remove(livre);
        livre.setAuteur(null);
    }

    public Long getId() {
        return id;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getPrenom() {
        return prenom;
    }

    public void setPrenom(String prenom) {
        this.prenom = prenom;
    }

    public String getNationalite() {
        return nationalite;
    }

    public List<Livre> getLivres() {
        return livres;
    }

    @Override
    public String toString() {
        return prenom + " " + nom;
    }
}
