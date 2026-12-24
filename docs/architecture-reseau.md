# Architecture réseau et cloud · 0.1.32 B

Sur `develop`, seul le service d’adresses et d’itinéraires passe par le relais. Le téléphone calcule les scores de départ, les conseils de tenue et les vidéos de Story. Le partage dépend d’une action de l’utilisateur.

```mermaid
flowchart LR
  A[Android Bike Weather Test] -->|Ville, prévisions, air| M[Open-Meteo]
  A -->|Tuiles via MapLibre| O[OpenStreetMap]
  A -->|Attestation Debug| F[Firebase App Check Test]
  A -->|HTTPS avec jeton App Check| W[Worker bike-weather-api-dev]
  W -->|Clés publiques JWKS| F
  W -->|Réservation de quota| D[Durable Object Budget]
  W -->|Adresse ou coordonnées et clé HeiGIT| H[api.heigit.org]
```

## Environnements

| Variante | Projet Firebase et identité Android | Accès au relais |
|---|---|---|
| Debug · Bike Weather Test | Bike Weather Test · `fr.bikeweather.debug` | App Check Debug avec installation autorisée, `bike-weather-api-dev.walid-kebbati.workers.dev` |
| Release · Bike Weather | Bike Weather · `fr.bikeweather` | Fournisseur Play Integrity intégré. Adresse du relais vide, Trajet désactivé côté réseau. |

Le Worker `bike-weather-api-test` reste associé à la [0.1.31](recette-0.1.31.md). Ne pas y déployer le code dev. Une branche Git ne change ni le projet Firebase ni le Worker déployé. Ce sont la variante Android et la configuration Wrangler qui déterminent les cibles.

## Parcours d’une demande

1. Android demande au SDK un jeton App Check, réutilise le jeton valide et le joint dans `X-Firebase-AppCheck`. Après un 401, il force une seule actualisation. Le secret de débogage autorise une installation dans Firebase Test. Il ne doit jamais être envoyé au Worker.
2. Le [Worker](../backend/dev/api.js) vérifie la configuration et la présence du jeton. GATE limite les demandes par IP à 45 par minute localement au point de présence Cloudflare. [auth.js](../backend/dev/auth.js) vérifie avec jose la signature RS256, le type JWT, l’émetteur, le projet destinataire, l’application et les dates. Les clés publiques Firebase sont mises en cache jusqu’à six heures. Un jeton peut être réutilisé jusqu’à expiration. App Check ne fournit pas d’identité utilisateur.
3. `GET /` indique seulement le service et la version. `POST /v1/check` vérifie l’accès et la présence de la configuration sans consommer HeiGIT. Seul un appel métier confirme la validité de la clé.
4. Après validation du JSON (2 048 octets maximum) et réservation du quota, `POST /v1/search` interroge Pelias pour six suggestions au plus. `POST /v1/route` demande un trajet vélo cycling-regular en GeoJSON. Le Worker construit la requête et envoie uniquement sa propre authentification à HeiGIT. Le délai maximal de cet appel est de 20 secondes.

## Compteurs et confidentialité

| Opération | Par IP sur 1 min | Ensemble du relais sur 1 min | Ensemble du relais sur 24 h |
|---|---:|---:|---:|
| Recherche | 15 | 30 | 900 |
| Itinéraire | 6 | 35 | 1 800 |

Les [seuils](../backend/dev/config.js) portent sur des fenêtres glissantes. Wrangler configure le [Durable Object](../backend/dev/worker.js) partagé `dev-v1` avec stockage SQLite. Les compteurs par IP sont en mémoire et peuvent disparaître au redémarrage. Les réservations globales persistent même si le fournisseur échoue. Le compteur ne conserve ni adresse ni tracé. Aucun service D1 à administrer.

Un 429 peut venir de Cloudflare, du compteur ou de HeiGIT. Respecter Retry-After lorsqu’il est présent. Comparer les usages au tableau de bord HeiGIT si la clé sert aussi à l’ancien Worker. Les plafonds du relais ne couvrent que ses propres appels. Vérifier les offres et [conditions des API](etude-api.md) avant diffusion ou monétisation.

Les services contactés directement voient l’IP du téléphone et, selon la requête, la ville, les coordonnées météo ou les tuiles. Cloudflare reçoit les recherches de Trajet et les extrémités du parcours puis les transmet à HeiGIT. Ne pas journaliser les corps, en-têtes ou jetons. Conserver la clé HeiGIT dans les secrets Cloudflare et les configurations Firebase locales hors Git.

## Exploitation

Suivre le [guide Windows](../backend/dev/README.md) pour les scripts Wrangler, la rotation de clé, la révocation d’un appareil et le retour arrière. Après chaque mise à jour, rejouer la [recette](recette-0.1.32.md). Avant Google Play, prévoir un Worker distinct, vérifier les identifiants Firebase de production et le certificat de signature Play, tester Play Integrity depuis une piste interne et confirmer le refus des jetons de test.
