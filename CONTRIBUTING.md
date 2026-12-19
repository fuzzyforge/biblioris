# Contribuer à Biblioris

Merci de votre intérêt pour **Biblioris** ! Toute contribution (correction de bug, nouvelle source d'enrichissement Camel, amélioration UI/UX, documentation) est la bienvenue.

## Prérequis

- **Java 21** (JDK) et **Maven 3.9+**
- **Node.js 22+** et `npm`
- **Docker** et **Docker Compose** (pour tester la stack complète en local)

## Mise en place locale

```bash
git clone https://github.com/fuzzyforge/biblioris.git
cd biblioris

# Backend : lancer les tests unitaires
mvn -f biblioris-backend/pom.xml test

# Frontend PWA : installer et vérifier le build
cd biblioris-web
npm ci
npm run build
```

Pour lancer toute la stack localement (PostgreSQL + Keycloak + Backend + PWA) :

```bash
mvn -f biblioris-backend/pom.xml clean package jib:dockerBuild
docker compose -f demo/docker-compose.yml up -d --build
```

Pour éditer et prévisualiser la documentation (`biblioris-doc/`) en direct sur `http://localhost:4200` :

```bash
mvn -f biblioris-doc/pom.xml yupiik-tools:serve-minisite
```

## Conventions

- **Branches** : créer une branche dédiée depuis `master` (ex. `feat/discogs-search`, `fix/bnf-parser`).
- **Commits** : messages courts et explicites avec préfixe :
  - `feature:` nouvelle fonctionnalité
  - `fix:` correction de bug
  - `docs:` documentation
  - `infra:` Docker, déploiement, Keycloak/Pocket ID
  - `ci:` workflows GitHub Actions
  - `refactor:` / `test:` refactorisation ou tests
- **Tests** : toute nouvelle logique backend (route Camel, parseur, sécurité OIDC) doit être couverte par un test unitaire JUnit 5 dans `biblioris-backend/src/test/`.
- **Sécurité** : ne jamais committer de secrets, clés API (Google Books, Discogs…) ou fichiers `.env`.

## Ouvrir une Pull Request

1. Vérifiez que `mvn -f biblioris-backend/pom.xml test` et `cd biblioris-web && npm run build` passent sans erreur.
2. Si votre changement impacte l'API, la configuration ou le déploiement, mettez à jour la documentation dans `biblioris-doc/src/main/minisite/content/`.
3. Ouvrez une Pull Request en remplissant le modèle proposé et en décrivant clairement le besoin et comment tester.

## Licence des contributions

En contribuant à ce dépôt, vous acceptez que vos contributions soient distribuées sous la licence **Apache License 2.0** (voir [LICENSE](LICENSE)).
