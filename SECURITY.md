# Politique de sécurité

## Versions supportées

Les correctifs de sécurité sont appliqués sur la branche principale (`master`) et publiés automatiquement dans les images `:latest` sur `ghcr.io/fuzzyforge/`.

## Signaler une vulnérabilité

**Merci de ne pas ouvrir d'issue publique** pour une faille de sécurité (authentification OIDC/JWT, injection SQL, exposition de données, XSS, etc.).

Utilisez de préférence le signalement privé GitHub :
- Onglet **Security → Advisories → Report a vulnerability** sur `https://github.com/fuzzyforge/biblioris/security/advisories/new`.

Nous accuserons réception sous quelques jours et coordonnerons le correctif avant toute divulgation publique.

## Bonnes pratiques d'auto-hébergement

- Utilisez toujours **HTTPS** en production (requis pour les Passkeys WebAuthn et la caméra).
- Ne committez jamais votre fichier `.env`, votre `POCKET_ID_ENCRYPTION_KEY`, ni vos clés API (`GOOGLE_BOOKS_API_KEY`, `DISCOGS_TOKEN`).
- Sauvegardez régulièrement la base PostgreSQL et la clé de chiffrement Pocket ID.
