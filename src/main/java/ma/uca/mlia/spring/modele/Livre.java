package ma.uca.mlia.spring.modele;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "livre")
public class Livre {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String titre;

    @Column(unique = true, length = 20)
    private String isbn;

    @Column(precision = 8, scale = 2)
    private BigDecimal prix;

    private LocalDate parution;

    /**
     * Verrouillage optimiste : Hibernate ajoute un predicat "WHERE version = ?"
     * et incremente le champ a chaque mise a jour. Deux transactions
     * concurrentes ne peuvent donc pas s'ecraser silencieusement.
     */
    @Version
    private int version;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Auteur auteur;

    /**
     * Cote proprietaire de la table de jointure.
     *
     * CASCADE.MERGE et non PERSIST : un referentiel de categories partage entre
     * plusieurs livres est forcement detache apres la fermeture de la session
     * qui l'a cree ; persist() refuse une entite detachee
     * ("detached entity passed to persist"), merge() la rattache.
     */
    @ManyToMany(cascade = {CascadeType.MERGE, CascadeType.PERSIST})
    @JoinTable(name = "livre_categorie",
            joinColumns = @JoinColumn(name = "livre_id"),
            inverseJoinColumns = @JoinColumn(name = "categorie_id"))
    private Set<Categorie> categories = new HashSet<>();

    protected Livre() {
    }

    public Livre(String titre, String isbn, BigDecimal prix, LocalDate parution) {
        this.titre = titre;
        this.isbn = isbn;
        this.prix = prix;
        this.parution = parution;
    }

    public void ajouterCategorie(Categorie categorie) {
        categories.add(categorie);
    }

    public Long getId() {
        return id;
    }

    public String getTitre() {
        return titre;
    }

    public void setTitre(String titre) {
        this.titre = titre;
    }

    public String getIsbn() {
        return isbn;
    }

    public void setIsbn(String isbn) {
        this.isbn = isbn;
    }

    public BigDecimal getPrix() {
        return prix;
    }

    public void setPrix(BigDecimal prix) {
        this.prix = prix;
    }

    public LocalDate getParution() {
        return parution;
    }

    public void setParution(LocalDate parution) {
        this.parution = parution;
    }

    public int getVersion() {
        return version;
    }

    public Auteur getAuteur() {
        return auteur;
    }

    public void setAuteur(Auteur auteur) {
        this.auteur = auteur;
    }

    public Set<Categorie> getCategories() {
        return categories;
    }

    @Override
    public String toString() {
        return titre + (auteur != null ? " (" + auteur + ")" : "");
    }
}
