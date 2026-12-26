# Rapport TP 5 — Intégration de Spring et Hibernate

## 1. Objectif

Montrer ce que Spring apporte réellement à une couche de persistance Hibernate, en comparant
terme à terme avec le TP 4 où tout était manuel.

Le fil conducteur est la **frontière transactionnelle** : qui décide quand une unité de travail
commence et se termine, et quelles conséquences en découlent.

## 2. Du TP 4 au TP 5

### TP 4 — unité de travail par appel

```java
public Optional<Auteur> trouverAuteur(Long id) {
    try (Session session = sessionFactory.openSession()) {
        Transaction tx = session.beginTransaction();
        try {
            Auteur auteur = session.get(Auteur.class, id);
            tx.commit();
            return Optional.of(auteur);
        } catch (RuntimeException e) {
            tx.rollback();
            throw e;
        }
    }
}
```

Chaque méthode ouvre et ferme sa propre session. Créer un auteur **puis** ses livres constitue
deux transactions : une erreur sur le second laisse le premier en base.

### TP 5 — unité de travail par cas d'usage

```java
@Transactional
public Auteur creerAuteurAvecLivres(String nom, ..., List<Livre> ouvrages) {
    Auteur auteur = new Auteur(nom, prenom, nationalite);
    ouvrages.forEach(auteur::ajouterLivre);
    return auteurs.save(auteur);          // cascade : livres inclus dans la même transaction
}
```

Une seule transaction, un seul point de décision. Spring ouvre la transaction avant de
pénétrer dans la méthode et la valide (ou l'annule) en sortant.

## 3. Le mécanisme de proxy

`@Transactional` ne fait rien « par magie » : Spring enveloppe le bean dans un proxy dont
l'intercepteur (`TransactionInterceptor`) ouvre la transaction puis appelle la méthode réelle.

Conséquences pratiques, vérifiées en TP :

1. Le bean doit être injecté par le conteneur — un `new BibliothequeService(...)` n'a pas de
   transaction.
2. Un appel **interne** (`this.autreMethode()`) ne passe pas par le proxy : l'annotation sur la
   méthode appelée est ignorée. C'est un piège classique.
3. `readOnly = true` au niveau de la classe s'applique à toutes les méthodes non annotées
   autrement.

## 4. Atomicité démontrée

```java
@Transactional
public void creerPuisEchouer(String nom) {
    Auteur auteur = new Auteur(nom, "Test", "MA");
    auteur.ajouterLivre(new Livre("Ouvrage " + nom, null, new BigDecimal("10.00"), LocalDate.now()));
    auteurs.save(auteur);
    throw new IllegalStateException("Echec simule apres insertion");
}
```

Résultat mesuré par `rollbackComplet` :

```
auteurs.count() == auteursAvant
livres.count()  == livresAvant
```

Sans `@Transactional`, l'auteur serait resté en base. Ce test est donc la preuve directe de
l'apport de Spring.

Point de détail : Spring annule par défaut sur `RuntimeException` uniquement. Une exception
**vérifiée** (`Exception` non runtime) valide la transaction sans le signaler — comportement
surprenant qu'il faut connaître, et que l'on corrige avec
`@Transactional(rollbackFor = Exception.class)`.

## 5. Repositories Spring Data

### Dérivation de requête

```java
List<Livre> findByPrixLessThanOrderByPrixAsc(BigDecimal seuil);
long        countByPrixGreaterThan(BigDecimal seuil);
List<Livre> findByAuteurNom(String nom);
```

`findByAuteurNom` traverse l'association `Livre.auteur` : Spring produit la jointure
correspondante. Vérifié par le test `requeteDeriveeSurAssociation`.

Cette dérivation est pratique mais devient illisible au-delà de trois critères : il faut alors
passer à `@Query`, comme pour `livresAvecCategories`.

### Requêtes JPQL explicites

```java
@Query("select l from Livre l join fetch l.auteur where l.categories is not empty")
List<Livre> livresAvecCategories();
```

`categories is not empty` est une expression JPQL spécifique aux collections ; l'équivalent SQL
serait un `EXISTS`. Le test vérifie les deux états : liste vide avant ajout d'une catégorie,
puis une entrée après.

### Mise à jour en masse

```java
@Modifying(clearAutomatically = true, flushAutomatically = true)
@Query("update Livre l set l.prix = l.prix * :facteur")
int augmenterTousLesPrix(BigDecimal facteur);
```

`clearAutomatically` est indispensable : sans lui, la session conserve des entités avec
l'ancien prix et l'application afficherait des données obsolètes. Ce paramètre n'existe pas en
Hibernate brut ; c'est un apport direct de Spring Data, et une source d'incohérence fréquente
si on l'oublie.

## 6. LazyLoading dans et hors transaction

### Dans la transaction

```java
@Transactional(readOnly = true)
public List<String> titresDeLAuteur(String nom) {
    return auteurs.findByNomAvecLivres(nom)   // left join fetch
            .map(a -> a.getLivres().stream().map(Livre::getTitre).sorted().toList())
            .orElse(List.of());
}
```

Résultat : `["Les Miserables", "Notre-Dame de Paris"]` trié alphabétiquement.

### Hors transaction

```java
Auteur detache = auteurs.findAll().stream()...findFirst().orElseThrow();
detache.getLivres().size();     // LazyInitializationException
```

Le test vérifie l'exception elle-même. C'est volontaire : documenter le piège vaut mieux que
le contourner par `@Transactional` sur le test.

### Pourquoi les tests ne sont pas annotés `@Transactional`

En test Spring, `@Transactional` sur la classe de test provoque un rollback automatique, très
pratique, mais **change le comportement observé** : la session reste ouverte pendant tout le
test, donc aucune `LazyInitializationException` ne peut apparaître, et les entités ne sont
jamais vraiment détachées.

Ce TP nettoie donc explicitement la base dans `@BeforeEach` et n'ouvre aucune transaction de
test. C'est plus proche de la production.

## 7. Configuration

```properties
spring.datasource.url=jdbc:h2:mem:tp5;DB_CLOSE_DELAY=-1
spring.jpa.hibernate.ddl-auto=create-drop
spring.jpa.open-in-view=false
logging.level.org.hibernate.SQL=DEBUG
```

**`spring.jpa.open-in-view=false`** est un choix délibéré. Par défaut, Spring Boot maintient
la session ouverte pendant toute la requête HTTP, ce qui supprime les
`LazyInitializationException` mais masque les problèmes de chargement (et garde une connexion
occupée pendant la vue). Le désactiver oblige à charger ce qui est nécessaire dans la couche
service — c'est la pratique recommandée.

## 8. Différences mesurables TP 4 / TP 5

| Aspect | TP 4 | TP 5 |
|---|---|---|
| Lignes de code DAO | ~150, écrites à la main | 0 (générées) |
| Gestion de session | explicite, répétée | implicite |
| Atomicité d'un cas d'usage | non | oui |
| Mise à jour en masse + invalidation du cache de session | à faire manuellement | `clearAutomatically` |
| Test d'intégration | `SessionFactory` construite à la main | `@SpringBootTest` |

## 9. Limites

- **Une seule base** : pas de transaction distribuée entre plusieurs microservices.
- **`ddl-auto`** : acceptable en TP, jamais en production (Flyway / Liquibase requis).
- **Pas de cache de second niveau** ici : ajouté au TP 4 pour rester isolé, il serait combiné
  avec Spring Cache en production.
- **Pas de couche web** : l'application est en mode `none` pour se concentrer sur la
  persistance. Les contrôleurs REST sont l'objet du TP 8.
