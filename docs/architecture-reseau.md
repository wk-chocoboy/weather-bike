# Architecture réseau et cloud · 0.1.38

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
  V -->|Adresse ou coordonnées et clé HeiGIT| H
  V -->|Clés publiques| J[Firebase JWKS]
  W -->|Clés publiques| J
  W -->|Réservation de quota| D[Durable Object Budget]
  W -->|Adresse ou coordonnées et clé HeiGIT| H[api.heigit.org]
```

## Fraîcheur des prévisions

Depuis la 0.1.36, l’écran relit l’heure lorsque la date de réception change et à chaque minute. Les deux vues de comparaison utilisent la même horloge. Une réponse arrivée entre deux minutes ne produit donc plus un âge négatif artificiel. Le cache météo, la durée de validité de 30 minutes et les appels réseau restent inchangés.

## Comparaison sur sept jours depuis la 0.1.37

La requête météo du lieu demande 172 heures de prévisions et une heure passée. La plage couvre les sept dates locales et la fin des sorties. Les réponses peuvent être plus volumineuses. Ouvrir une journée filtre les heures déjà reçues entre deux minuits locaux, y compris les jours de 23 ou 25 heures. Un cache incomplet peut limiter les jours disponibles.

Pour un trajet, la requête météo des trois étapes demande 171 heures plus la durée en heures arrondie au supérieur à 10 km/h, avec un plafond de 384 heures. La requête d’air des étapes est limitée à 96 heures en 0.1.37. La disponibilité réelle dépend du fournisseur. Un AQI manquant reste indéterminé.

## Environnements

| Variante | Projet Firebase et identité Android | Accès au relais |
|---|---|---|
| Debug · Bike Weather Test | Bike Weather Test · `fr.bikeweather.debug` | App Check Debug avec installation autorisée, `bike-weather-api-dev.walid-kebbati.workers.dev` |
| Release · Bike Weather | Bike Weather · `fr.bikeweather` | Fournisseur Play Integrity intégré. `bike-weather-api-prod.walid-kebbati.workers.dev` actif avec la clé HeiGIT. Trajet Tour Eiffel → Louvre réussi en test interne. |

Le Worker `bike-weather-api-test` reste associé à la [0.1.31](recette-0.1.31.md). Ne pas y déployer le code dev. Une branche Git ne change ni le projet Firebase ni le Worker déployé. Ce sont la variante Android et la configuration Wrangler qui déterminent les cibles.

Les deux configurations utilisent les mêmes sources dans backend/dev. Le script deploy-dev.bat sélectionne wrangler.toml et deploy-prod.bat sélectionne wrangler.prod.toml. Chaque cible possède ses propres identifiants Firebase, son secret, son espace GATE et son compteur. Les deux secrets contiennent la même clé HeiGIT. Les quotas changent au déploiement de chaque Worker.

Le compteur local Android, les boutons de diagnostic et le fournisseur Debug sont réservés à Bike Weather Test. Le compteur Cloudflare protège chaque relais indépendamment de cette interface. Firebase applique la politique d’attestation. Aucun jeton Debug ne doit être enregistré dans le projet de production.

## Comment Bike Weather calcule un trajet en PROD

Ce schéma simplifie les échanges entre le SDK Android, Google Play et Firebase. La première étape intervient quand l’application a besoin d’un nouveau jeton.

```text
📱 Application Android
        │
        ├── ① Demande un jeton de sécurité
        ▼
🔥 Firebase App Check
        │
        ▼
🛡️ Google Play Integrity
        │
        ├── Vérifie l'authenticité de l'application
        ├── Vérifie sa signature
        └── Vérifie sa licence Google Play
        │
        ▼
🔥 Firebase délivre un jeton valable 1 heure
        │
        ▼
📱 Application Android
        │
        ├── ② Envoie la demande + le jeton
        ▼
☁️ Cloudflare Worker PROD
        │
        ├── Vérifie le jeton Firebase
        ├── Contrôle les quotas
        └── Ajoute la clé secrète HeiGIT
        │
        ▼
🗺️ HeiGIT (OpenRouteService)
        │
        └── Calcule l'itinéraire
        ▼
☁️ Cloudflare Worker PROD
        │
        └── Retourne le résultat
        ▼
📱 Application Android
```

**Qui signe quoi ?** Le développeur signe l’AAB sur son PC avec la clé d’envoi. Son mot de passe reste sur le PC. Google Play signe les APK distribués avec la clé de signature de l’application. L’empreinte SHA-256 enregistrée dans App Check identifie le certificat de cette clé. La configuration PROD exige les verdicts `PLAY_RECOGNIZED` et `LICENSED`.

**Où passent les données ?** Firebase signe le jeton App Check. Le téléphone transmet directement au Worker le jeton et la recherche ou les coordonnées. Le Worker vérifie le jeton avec les clés publiques Firebase. Il garde la clé HeiGIT côté serveur et renvoie le résultat à Android. Les adresses, les coordonnées du trajet et le résultat ne transitent pas par Firebase dans ce circuit.

**Pourquoi les compteurs diffèrent-ils ?** Android peut réutiliser le même jeton pendant sa durée de validité. Deux recherches et un calcul peuvent donc utiliser un seul jeton et consommer trois appels HeiGIT. Les statistiques Play Integrity sont agrégées et peuvent arriver en décalé. Un nouveau trajet réussi via le Worker indique que le jeton a été accepté, sans détailler les verdicts Google.

## Parcours d’une demande

1. Android demande au SDK un jeton App Check, réutilise le jeton valide et le joint dans `X-Firebase-AppCheck`. Après un 401, il force une seule actualisation. Le secret de débogage autorise une installation dans Firebase Test. Il ne doit jamais être envoyé au Worker.
2. Le [Worker](../backend/dev/api.js) vérifie la configuration et la présence du jeton. GATE limite les demandes par IP à 45 par minute localement au point de présence Cloudflare. [auth.js](../backend/dev/auth.js) vérifie avec jose la signature RS256, le type JWT, l’émetteur, le projet destinataire, l’application et les dates. Les clés publiques Firebase sont mises en cache jusqu’à six heures. Un jeton peut être réutilisé jusqu’à expiration. App Check ne fournit pas d’identité utilisateur.
3. `GET /` indique seulement le service et la version. `POST /v1/check` vérifie l’accès et la présence de la configuration sans consommer HeiGIT. Seul un appel métier confirme la validité de la clé.
4. Après validation du JSON (2 048 octets maximum) et réservation du quota, `POST /v1/search` interroge Pelias pour six suggestions au plus. `POST /v1/route` demande un trajet vélo cycling-regular en GeoJSON. Le Worker construit la requête et envoie uniquement sa propre authentification à HeiGIT. Le délai maximal de cet appel est de 20 secondes.

## Compteurs et confidentialité

| Opération | Par IP sur 1 min | Ensemble du relais sur 1 min | Ensemble du relais sur 24 h |
|---|---:|---:|---:|
| DEV · Recherche | 10 | 10 | 300 |
| DEV · Itinéraire | 5 | 5 | 200 |
| PROD pilote · Recherche | 3 | 80 | 2 400 |
| PROD pilote · Itinéraire | 2 | 30 | 1 600 |

Après déploiement des deux configurations, les Workers partagent la clé HeiGIT et peuvent réserver ensemble 2 700 recherches et 1 800 itinéraires sur 24 h. Voir [la répartition et l’ordre de déploiement](../backend/dev/DEPLOIEMENT-PROD.md).

Les [seuils](../backend/dev/config.js) portent sur des fenêtres glissantes. Wrangler configure le [Durable Object](../backend/dev/worker.js) de chaque cible (`dev-v1` ou `prod-v1`) avec stockage SQLite. Les compteurs par IP sont en mémoire et peuvent disparaître au redémarrage. Les réservations globales persistent même si le fournisseur échoue. Le compteur ne conserve ni adresse ni tracé. Aucun service D1 à administrer.

Un 429 peut venir de Cloudflare, du compteur ou de HeiGIT. Respecter Retry-After lorsqu’il est présent. Comparer les usages au tableau de bord HeiGIT si la clé sert aussi à l’ancien Worker. Les plafonds du relais ne couvrent que ses propres appels. Vérifier les offres et [conditions des API](etude-api.md) avant diffusion ou monétisation.

Les services contactés directement voient l’IP du téléphone et, selon la requête, la ville, les coordonnées météo ou les tuiles. Cloudflare reçoit les recherches de Trajet et les extrémités du parcours puis les transmet à HeiGIT. Ne pas journaliser les corps, en-têtes ou jetons. Conserver la clé HeiGIT dans les secrets Cloudflare et les configurations Firebase locales hors Git.

## Exploitation

Suivre le [guide Windows](../backend/dev/README.md) pour les scripts Wrangler, la rotation de clé, la révocation d’un appareil et le retour arrière. Après chaque mise à jour, rejouer la [recette](recette-0.1.36.md). Avant Google Play, suivre le [guide PROD](../backend/dev/DEPLOIEMENT-PROD.md), vérifier les identifiants Firebase de production et le certificat de signature Play, tester Play Integrity depuis une piste interne et confirmer le refus des jetons de test.

## Site public et maintenance

Le projet Cloudflare Pages `bike-weather` héberge la vitrine V1.1 et les pages d’information. Dans MainActivity.kt, PublicLinks lance ACTION_VIEW sur une URL fixe après un appui. Seul le choix de langue influe sur cette URL. L’application n’y joint ni position, ni adresse, ni jeton App Check. L’hébergeur reçoit les informations de connexion du navigateur. Les quotas des Workers de trajet ne couvrent pas ces visites.

La page de suppression explique l’effacement local et propose un lien mailto. L’utilisateur doit envoyer le message. Aucun effacement distant automatique. Pour actualiser le site, créer un déploiement dans le projet Pages existant avec les fichiers statiques à la racine du ZIP, dont index.html et _headers. Conserver la version précédente pour le retour arrière. Rejouer les [contrôles publics](recette-0.1.35.md) après chaque mise à jour et maintenir les URL des versions Android déjà installées.

## Diagnostic et langue en 0.1.35

La variante compilée détermine les diagnostics, quelle que soit la piste de diffusion. Dans Debug, ApiUsage compte localement les tentatives et estime la consommation. Les boutons permettent de vérifier App Check et le relais. Dans [Release](../src/release/java/fr/bikeweather/AppCheck.kt), AppCheckDiagnostic et les fonctions de comptage ne font rien. App Check utilise Play Integrity pour protéger les appels au relais. Les quotas côté Worker continuent à s’appliquer.

La recherche de ville indique à Open-Meteo la langue de l’application (fr ou en). Le choix de langue influe aussi sur les liens publics, sans modifier le projet Firebase ni le Worker cible.

## Version 0.1.38 · limites et conservation

OkHttp annule les appels avec leur coroutine. La lecture après décompression est bornée à 128 Kio pour la recherche et le diagnostic, 1 Mio pour la météo et l’air et 4 Mio pour le tracé. Les requêtes de tuiles restent séparées.

La ville choisie reste mémorisée jusqu’au remplacement ou à l’oubli. En V13, les coordonnées automatiques expirent après six heures. La préférence followDevice reste distincte. Au retour au premier plan, MainActivity demande une actualisation ponctuelle si le mode automatique est actif et la permission déjà accordée. Aucun suivi en arrière-plan. Le choix manuel d’une ville ou l’oubli du lieu désactive ce mode. Au démarrage ou au chargement suivant, le modèle retire les données expirées du stockage privé. Le trajet actif peut rester en mémoire. La suppression manuelle annule aussi les requêtes et vide les trajets récents.

Au démarrage, le nettoyage vise les fichiers temporaires Story de plus de 24 h. Le partage actualise la date du MP4. Les copies enregistrées par l’utilisateur restent indépendantes.
