# TP 5 — Intégration de Spring et Hibernate

Suite du TP 4 : le même modèle (Auteur / Livre / Categorie) est désormais **piloté par
Spring Boot + Spring Data JPA**. La gestion manuelle des sessions et des transactions
disparaît au profit de `@Transactional` et de repositories générés.

## Ce que le TP 5 apporte par rapport au TP 4

| TP 4 (Hibernate seul) | TP 5 (Spring + Hibernate) |
|---|---|
| `sessionFactory.openSession()` à chaque appel | géré par le conteneur |
| `tx.begin()` / `tx.commit()` / `tx.rollback()` manuels | `@Transactional` |
| `dao.dansUneSession(...)` répété | injection du repository |
| une transaction **par** appel DAO | une transaction par **cas d'usage** |
| implémentation du DAO écrite à la main | générée depuis les signatures |

Conséquence la plus importante : dans le TP 4, deux appels DAO consécutifs constituent deux
transactions distinctes — une erreur au milieu laisse la base dans un état partiel. Dans le TP 5,
`creerAuteurAvecLivres` est atomique.

## Résultats

```
mvn clean test   →  Tests run: 9, Failures: 0, Errors: 0, Skipped: 0
```

## Repositories générés

```java
public interface LivreRepository extends JpaRepository<Livre, Long> {

    List<Livre> findByPrixLessThanOrderByPrixAsc(BigDecimal seuil);

    List<Livre> findByAuteurNom(String nom);          // traversée d'association

    long countByPrixGreaterThan(BigDecimal seuil);

    @Query("select l from Livre l join fetch l.auteur where l.categories is not empty")
    List<Livre> livresAvecCategories();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Livre l set l.prix = l.prix * :facteur")
    int augmenterTousLesPrix(BigDecimal facteur);
}
```

Aucune classe n'implémente ces interfaces : Spring Data construit le proxy au démarrage à
partir du nom des méthodes et du type de retour.

## Transactions : démonstrations

### Atomicité

```java
@Transactional
public void creerPuisEchouer(String nom) {
    Auteur auteur = new Auteur(nom, "Test", "MA");
    auteur.ajouterLivre(new Livre("Ouvrage " + nom, null, new BigDecimal("10.00"), LocalDate.now()));
    auteurs.save(auteur);
    throw new IllegalStateException("Echec simule apres insertion");
}
```

Le test vérifie qu'après l'exception :

```
auteurs.count() == auteursAvant    (aucun auteur ajouté)
livres.count()  == livresAvant     (aucun livre ajouté)
```

Spring intercepte l'exception non vérifiée et déclenche le `rollback` : l'insertion déjà
effectuée est annulée.

### `readOnly = true` par défaut

```java
@Service
@Transactional(readOnly = true)
public class BibliothequeService { ... }
```

Au niveau de la classe, puis surchargé sur les méthodes d'écriture. Hibernate n'effectue alors
aucun flush sale sur les consultations : cela évite des `UPDATE` inutiles.

### Pourquoi les tests n'utilisent pas `@Transactional`

Les tests Spring enveloppent habituellement chaque méthode dans une transaction annulée à la
fin (`@Rollback`). C'est pratique, mais cela **masque** les problèmes de frontière
transactionnelle : une entité ne serait jamais vraiment détachée, donc
`LazyInitializationException` ne pourrait pas se produire.

Les tests de ce TP ne sont donc **pas** annotés `@Transactional` ; le nettoyage se fait
explicitement dans `@BeforeEach`. Le test `lazyHorsTransactionEchoue` fonctionne précisément
parce que la transaction est terminée au moment de l'accès.

## LazyLoading au sein de la transaction

```java
public List<String> titresDeLAuteur(String nom) {
    return auteurs.findByNomAvecLivres(nom)          // join fetch
            .map(a -> a.getLivres().stream().map(Livre::getTitre).sorted().toList())
            .orElse(List.of());
}
```

Deux garanties :

1. `@Transactional(readOnly = true)` garde la session ouverte pendant la méthode : le proxy
   peut être initialisé.
2. `left join fetch a.livres` charge tout en une requête plutôt qu'en une par auteur.

Le test miroir `lazyHorsTransactionEchoue` montre ce qui arrive quand on sort de la
transaction avec une collection non initialisée :

```
org.hibernate.LazyInitializationException: could not initialize proxy
```

C'est l'erreur la plus fréquente des débutants avec Spring Data JPA.

## Requêtes observées dans les tests

Extraits de [docs/sortie-tests.txt](docs/sortie-tests.txt) :

```sql
select l1_0.id,l1_0.auteur_id,l1_0.isbn,l1_0.parution,l1_0.prix,l1_0.titre,l1_0.version
from livre l1_0

insert into auteur (nationalite,nom,prenom,id) values (?,?,?,default)
insert into livre (auteur_id,isbn,parution,prix,titre,version,id) values (?,?,?,?,?,?,default)
```

L'`insert` du livre référence `auteur_id` : la cascade de l'association fonctionne à
l'intérieur d'une seule transaction.

## Les 9 tests

| Test | Ce qu'il prouve |
|---|---|
| `repositoriesGeneres` | 2 auteurs, 3 livres, tri par prix correct |
| `rollbackComplet` | les compteurs sont inchangés après l'exception |
| `cascadeDansLaTransaction` | le livre est enregistré via l'auteur |
| `chargementExpliciteDeLaCollection` | `join fetch` retourne les 2 livres triés |
| `lazyHorsTransactionEchoue` | `LazyInitializationException` hors transaction |
| `miseAJourEnMasseTransactionnelle` | 3 lignes mises à jour, prix 45 → 49,50 |
| `requeteDeriveeSurAssociation` | `findByAuteurNom` suit l'association |
| `jointureSurCollection` | `categories is not empty` filtre correctement |
| `requeteDeriveeAvecComparateur` | `countByPrixGreaterThan` → 2 puis 0 |

## Structure

```
tp5-spring-hibernate/
├── pom.xml                                 # spring-boot-starter-parent 3.3.5
├── src/main/java/ma/uca/mlia/spring/
│   ├── ApplicationSpringHibernate.java     # @EnableTransactionManagement
│   ├── modele/{Auteur, Livre, Categorie}.java
│   ├── dao/{AuteurRepository, LivreRepository}.java
│   └── service/BibliothequeService.java    # @Transactional
├── src/main/resources/application.properties
└── src/test/java/ma/uca/mlia/spring/IntegrationSpringHibernateTest.java
```

## Exécution

```bash
mvn clean test
```

Trace SQL complète : [docs/sortie-tests.txt](docs/sortie-tests.txt).
Analyse détaillée : [docs/RAPPORT-TP5.md](docs/RAPPORT-TP5.md).
