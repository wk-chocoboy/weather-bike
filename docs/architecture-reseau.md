# Architecture réseau et cloud · 0.1.35

Sur `develop`, seul le service d’adresses et d’itinéraires passe par le relais. Le téléphone calcule les scores de départ, les conseils de tenue et les vidéos de Story. Le partage dépend d’une action de l’utilisateur.

```mermaid
flowchart LR
  A[Android Bike Weather Test] -->|Ville, prévisions, air| M[Open-Meteo]
  A -->|Tuiles via MapLibre| O[OpenStreetMap]
  A -->|Attestation Debug| F[Firebase App Check Test]
  A -->|HTTPS avec jeton App Check| W[Worker bike-weather-api-dev]
  R[Android Release] -->|Play Integrity| P[Firebase App Check Production]
  R -->|HTTPS avec jeton App Check| V[Worker bike-weather-api-prod]
  A -->|Lien choisi| N[Navigateur externe]
  R -->|Lien choisi| N
  N -->|HTTPS| C[Cloudflare Pages · bike-weather.pages.dev]
  R --> M
  R --> O
  V --> E[Budget prod-v1]
  V -.->|Après activation| H
  V -->|Clés publiques| J[Firebase JWKS]
  W -->|Clés publiques| J
  W -->|Réservation de quota| D[Durable Object Budget]
  W -->|Adresse ou coordonnées et clé HeiGIT| H[api.heigit.org]
```

## Environnements

| Variante | Projet Firebase et identité Android | Accès au relais |
|---|---|---|
| Debug · Bike Weather Test | Bike Weather Test · `fr.bikeweather.debug` | App Check Debug avec installation autorisée, `bike-weather-api-dev.walid-kebbati.workers.dev` |
| Release · Bike Weather | Bike Weather · `fr.bikeweather` | Fournisseur Play Integrity intégré. `bike-weather-api-prod.walid-kebbati.workers.dev` déployé sans secret HeiGIT. POST /v1/check renvoie 503. |

Le Worker `bike-weather-api-test` reste associé à la [0.1.31](recette-0.1.31.md). Ne pas y déployer le code dev. Une branche Git ne change ni le projet Firebase ni le Worker déployé. Ce sont la variante Android et la configuration Wrangler qui déterminent les cibles.

Les deux configurations utilisent les mêmes sources dans backend/dev. Le script deploy-dev.bat sélectionne wrangler.toml et deploy-prod.bat sélectionne wrangler.prod.toml. Chaque cible possède ses propres identifiants Firebase, son secret, son espace GATE et son compteur. PROD a été déployé seul. Le DEV en ligne conserve sa version précédente.

Le compteur local Android, les boutons de diagnostic et le fournisseur Debug sont réservés à Bike Weather Test. Le compteur Cloudflare protège chaque relais indépendamment de cette interface. Firebase applique la politique d’attestation. Aucun jeton Debug ne doit être enregistré dans le projet de production.

## Parcours d’une demande

1. Android demande au SDK un jeton App Check, réutilise le jeton valide et le joint dans `X-Firebase-AppCheck`. Après un 401, il force une seule actualisation. Le secret de débogage autorise une installation dans Firebase Test. Il ne doit jamais être envoyé au Worker.
2. Le [Worker](../backend/dev/api.js) vérifie la configuration et la présence du jeton. GATE limite les demandes par IP à 45 par minute localement au point de présence Cloudflare. [auth.js](../backend/dev/auth.js) vérifie avec jose la signature RS256, le type JWT, l’émetteur, le projet destinataire, l’application et les dates. Les clés publiques Firebase sont mises en cache jusqu’à six heures. Un jeton peut être réutilisé jusqu’à expiration. App Check ne fournit pas d’identité utilisateur.
3. `GET /` indique seulement le service et la version. `POST /v1/check` vérifie l’accès et la présence de la configuration sans consommer HeiGIT. Seul un appel métier confirme la validité de la clé.
4. Après validation du JSON (2 048 octets maximum) et réservation du quota, `POST /v1/search` interroge Pelias pour six suggestions au plus. `POST /v1/route` demande un trajet vélo cycling-regular en GeoJSON. Le Worker construit la requête et envoie uniquement sa propre authentification à HeiGIT. Le délai maximal de cet appel est de 20 secondes.

## Compteurs et confidentialité

| Opération | Par IP sur 1 min | Ensemble du relais sur 1 min | Ensemble du relais sur 24 h |
|---|---:|---:|---:|
| DEV · Recherche | 15 | 30 | 900 |
| DEV · Itinéraire | 6 | 35 | 1 800 |
| PROD pilote · Recherche | 3 | 3 | 60 |
| PROD pilote · Itinéraire | 2 | 3 | 100 |

Avec une clé commune, les deux relais peuvent réserver ensemble 960 recherches et 1 900 itinéraires sur 24 h. Vérifier les plafonds réels, les limites par minute et les autres utilisateurs de la clé avant activation.

Les [seuils](../backend/dev/config.js) portent sur des fenêtres glissantes. Wrangler configure le [Durable Object](../backend/dev/worker.js) de chaque cible (`dev-v1` ou `prod-v1`) avec stockage SQLite. Les compteurs par IP sont en mémoire et peuvent disparaître au redémarrage. Les réservations globales persistent même si le fournisseur échoue. Le compteur ne conserve ni adresse ni tracé. Aucun service D1 à administrer.

Un 429 peut venir de Cloudflare, du compteur ou de HeiGIT. Respecter Retry-After lorsqu’il est présent. Comparer les usages au tableau de bord HeiGIT si la clé sert aussi à l’ancien Worker. Les plafonds du relais ne couvrent que ses propres appels. Vérifier les offres et [conditions des API](etude-api.md) avant diffusion ou monétisation.

Les services contactés directement voient l’IP du téléphone et, selon la requête, la ville, les coordonnées météo ou les tuiles. Cloudflare reçoit les recherches de Trajet et les extrémités du parcours puis les transmet à HeiGIT. Ne pas journaliser les corps, en-têtes ou jetons. Conserver la clé HeiGIT dans les secrets Cloudflare et les configurations Firebase locales hors Git.

## Exploitation

Suivre le [guide Windows](../backend/dev/README.md) pour les scripts Wrangler, la rotation de clé, la révocation d’un appareil et le retour arrière. Après chaque mise à jour, rejouer la [recette](recette-0.1.35.md). Avant Google Play, suivre le [guide PROD](../backend/dev/DEPLOIEMENT-PROD.md), vérifier les identifiants Firebase de production et le certificat de signature Play, tester Play Integrity depuis une piste interne et confirmer le refus des jetons de test.

## Site public et maintenance

Le projet Cloudflare Pages `bike-weather` héberge la vitrine V1.1 et les pages d’information. Dans MainActivity.kt, PublicLinks lance ACTION_VIEW sur une URL fixe après un appui. Seul le choix de langue influe sur cette URL. L’application n’y joint ni position, ni adresse, ni jeton App Check. L’hébergeur reçoit les informations de connexion du navigateur. Les quotas des Workers de trajet ne couvrent pas ces visites.

La page de suppression explique l’effacement local et propose un lien mailto. L’utilisateur doit envoyer le message. Aucun effacement distant automatique. Pour actualiser le site, créer un déploiement dans le projet Pages existant avec les fichiers statiques à la racine du ZIP, dont index.html et _headers. Conserver la version précédente pour le retour arrière. Rejouer les [contrôles publics](recette-0.1.35.md) après chaque mise à jour et maintenir les URL des versions Android déjà installées.

## Diagnostic et langue en 0.1.35

La variante compilée détermine les diagnostics, quelle que soit la piste de diffusion. Dans Debug, ApiUsage compte localement les tentatives et estime la consommation. Les boutons permettent de vérifier App Check et le relais. Dans [Release](../src/release/java/fr/bikeweather/AppCheck.kt), AppCheckDiagnostic et les fonctions de comptage ne font rien. App Check utilise Play Integrity pour protéger les appels au relais. Les quotas côté Worker continuent à s’appliquer.

La recherche de ville indique à Open-Meteo la langue de l’application (fr ou en). Le choix de langue influe aussi sur les liens publics, sans modifier le projet Firebase ni le Worker cible.
