# Bike Weather · Worker 0.1.33 · Pilote de production

**Mise à jour des quotas.** Le trajet Tour Eiffel → Louvre a fonctionné sur la version 0.1.35 installée via Google Play. Les deux Workers utilisent la même clé. Pour cette mise à jour, conserver les secrets et suivre l’ordre de déploiement ci-dessous.

## Tester localement

1. Extraire le ZIP dans un **nouveau dossier** sous D:\. Conserver intact le dossier BikeWeather-Worker-Dev-Windows. Depuis Git, les mêmes fichiers sont sous backend/dev.
2. Sous Windows x64, vérifier `node -v` (24 ou 26) et `npm.cmd -v`. Lancer **installation.bat**. Internet est nécessaire pour les dépendances.
3. Lancer **test.bat**. Vérifier 16 scénarios DEV, 13 PROD, puis deux simulations Wrangler avec STAGE dev et prod, GATE et BUDGET. Les jetons et les réponses HeiGIT sont simulés. Aucune publication.
4. S’arrêter ici pour la préparation. Le Worker DEV déjà en ligne et l’APK 0.1.32 B fonctionnent indépendamment de ce dossier.

## Cibles et protections

| Script de publication | Worker | Fichier Wrangler | Firebase Android | Compteur |
|---|---|---|---|---|
| deploy-dev.bat | bike-weather-api-dev | wrangler.toml | fr.bikeweather.debug | dev-v1 |
| deploy-prod.bat | bike-weather-api-prod | wrangler.prod.toml | fr.bikeweather | prod-v1 |

Les scripts exécutent les tests puis simulent la cible avant confirmation. Les deux configurations utilisent worker.js, api.js, auth.js et config.js. Les Durable Objects SQLite sont propres à chaque Worker. Les espaces de limitation GATE sont distincts. Garder la migration v1 et les noms des compteurs. Éviter la commande Wrangler sans configuration explicite, qui cible DEV par défaut.

Le Worker valide les jetons Firebase App Check du projet et de l’application attendus. Firebase applique la politique Play Integrity. Un jeton App Check ne précise pas au Worker si un secret Debug a servi. **Aucun jeton de débogage ne doit être autorisé dans Firebase Production.** Ne jamais copier les secrets du téléphone dans le ZIP.

## Avant de publier

- Vérifier le compte Cloudflare Free, noter les versions actives et contrôler les consommations HeiGIT. Le nom PROD doit être libre ou correspondre au Worker que tu souhaites mettre à jour.
- Contrôler dans Firebase Production que le numéro de projet et l’ID d’application Android correspondent à wrangler.prod.toml. Les tests vérifient ces identifiants publics. Si le projet change, actualiser aussi les références de test.mjs après vérification indépendante.
- Avant d’activer le secret, associer Play Integrity au bon projet Google Cloud, enregistrer dans App Check le SHA-256 du certificat de signature **Google Play** et configurer le fournisseur pour fr.bikeweather. Contrôler les exigences de reconnaissance et de licence pour la distribution Play.
- La variante Release cible déjà le Worker PROD. Voir le [guide de signature](../../docs/signature-android.md). Le premier test complet nécessite un AAB distribué par Google Play sur la piste interne.

## Budget de la clé partagée

Chaque cellule indique les plafonds par minute et sur 24 h. Les Workers utilisent des fenêtres glissantes indépendantes.

| Opération | DEV | PROD | Réserve | HeiGIT |
|---|---|---|---|---|
| Recherche | 10 et 300 | 80 et 2 400 | 10 et 300 | 100 et 3 000 |
| Trajet | 5 et 200 | 30 et 1 600 | 5 et 200 | 40 et 2 000 |

Par IP et par minute, DEV autorise 10 recherches et 5 trajets, PROD 3 recherches et 2 trajets. Les autres clients de la clé peuvent consommer la réserve.

Après validation, déployer **DEV en premier** avec `deploy-dev.bat`. Vérifier le fonctionnement et attendre 24 h pour laisser expirer les anciennes réservations DEV. Contrôler le solde HeiGIT avant de déployer avec `deploy-prod.bat`. Augmenter PROD en premier risquerait de dépasser les quotas de la clé.

## Publier le pilote lorsque tu es prêt

1. Lancer **deploy-prod.bat**. Vérifier STAGE prod et le nom bike-weather-api-prod. Choisir N pour se reconnecter si nécessaire. Vérifier le compte et le forfait. Taper **P** pour publier uniquement PROD ou **N** pour annuler. Refuser toute activation payante.
2. Noter l’URL workers.dev et la version retournées. Vérifier le nom exact. Au premier déploiement sans secret, GET / reste accessible et POST /v1/check doit renvoyer 503.
3. Dans Cloudflare → Workers & Pages → **bike-weather-api-prod** → Settings → Variables and Secrets, ajouter **HEIGIT_API_KEY** de type **Secret** dans Production et déployer. Ne jamais saisir TEST_TOKEN. Ne modifier aucun autre Worker. Laisser les journaux de requêtes désactivés.
4. Dans PowerShell, adapter le domaine si nécessaire après vérification du compte.

```powershell
$base = "https://bike-weather-api-prod.walid-kebbati.workers.dev"
curl.exe -i "$base/"
curl.exe -i -X POST "$base/v1/check"
```

Attendre 200 avec bike-weather-api-prod et 0.1.33 puis 401 sans jeton. Aucun appel HeiGIT. Un 200 sur ce POST sans jeton impose de retirer immédiatement le secret PROD. Un 503 indique une configuration incomplète. Le GET seul ne vérifie aucune autorisation.

5. Après activation, installer depuis la piste interne. Chercher deux lieux publics et calculer un trajet. Contrôler les quotas et l’absence de demande de code. Vérifier séparément que Bike Weather Test fonctionne toujours sur DEV. Ne pas publier sur le Store avant validation.

## Maintenance et incident

Après modification, refaire installation.bat si les dépendances changent, puis test.bat et déployer uniquement la cible voulue. Noter la version et les résultats. En cas d’incident, retirer le secret du Worker PROD et déployer ce retrait pour arrêter les appels. Si la clé fuit, la renouveler chez HeiGIT et remplacer le secret sur chaque Worker concerné. Pour annuler une mise à jour, restaurer une version compatible dans Deployments du Worker PROD, vérifier le secret et refaire les contrôles. Les données SQLite ne sont pas restaurées avec le code. Voir README.md, section 7, pour les codes HTTP et la reconnexion Wrangler.
