# Bike Weather · Worker 0.1.33 · Maintenance Windows

[Architecture et quotas](../../docs/architecture-reseau.md) · [Recette Android](../../docs/recette-0.1.33.md)

Depuis Git, ouvrir directement `backend\dev` sur la branche `develop`. Pour une installation existante, passer à la section 5 pour contrôler le service sans redéployer.

**Pour la production, suivre [DEPLOIEMENT-PROD.md](DEPLOIEMENT-PROD.md).** Les sections 3 à 5 ci-dessous concernent uniquement bike-weather-api-dev. Le Worker privé bike-weather-api-test sert encore à la 0.1.31. Ne pas le modifier. Le code commun reste dans backend/dev pour préserver les chemins existants. Aucune base D1 à créer. Wrangler déclare le compteur Durable Object avec stockage SQLite.

## 1. Préparer le PC

- Utiliser [Node.js 24 ou 26](https://nodejs.org/en/download) pour Windows x64, avec npm et l’ajout au PATH. Fermer puis rouvrir le terminal. Vérifier avec `node -v` (v24 ou v26) et `npm.cmd -v`. Aucun changement de politique PowerShell nécessaire.
- Extraire tout le ZIP dans un dossier local, par exemple `D:\BikeWeather-Worker-Dev-Windows`. Utiliser une seule copie de travail. Dans le dépôt complet, ce dossier correspond à `backend\dev`. Ne pas décompresser sur des modifications non sauvegardées.
- Le PC a besoin d’Internet pour installer et publier. Il peut être éteint après le déploiement. Aucun droit administrateur requis pour le Worker.

## 2. Installer et tester sans publier

1. Double-cliquer sur **installation.bat**. Attendre « OK - Installation terminee ». npm reconstruit uniquement node_modules à partir de package-lock.json. Relancer sur un nouveau PC ou après modification des dépendances.
2. Double-cliquer sur **test.bat**. Attendre « 17 scénarios DEV puis 13 PROD réussis » avec les seuils initiaux, puis « OK - Simulation terminee ». La simulation doit annoncer BUDGET (Durable Object) et GATE (Rate Limit). Aucun appel à HeiGIT, aucune publication.
3. En cas d’échec, lire la première erreur. Ne pas continuer avec un déploiement manuel.

## 3. Publier sur Cloudflare uniquement pour mettre à jour DEV

1. Vérifier dans [Workers & Pages](https://dash.cloudflare.com/) que le compte est le même que pour bike-weather-api-test et que le forfait est Free. Si bike-weather-api-dev existe déjà, vérifier son propriétaire et son contenu avant remplacement.
2. Lancer **deploy-dev.bat**. Il rejoue les tests et la simulation. À la question du compte, taper **N** si aucun compte ou un autre compte est affiché. Autoriser Wrangler dans le navigateur. Vérifier ensuite le compte affiché. Si plusieurs comptes sont disponibles, sélectionner celui du Worker existant. En cas de doute, annuler.
3. À « Publier bike-weather-api-dev uniquement ? », taper **O** pour publier ou **N** pour quitter. Refuser toute proposition payante. Wrangler applique la migration v1 du compteur Budget lors du premier déploiement. Conserver cette migration lors des mises à jour.
4. Vérifier que l’adresse annoncée correspond exactement à [bike-weather-api-dev.walid-kebbati.workers.dev](https://bike-weather-api-dev.walid-kebbati.workers.dev/). Une adresse différente impose de vérifier le compte et l’URL Android avant les tests. La racine publique indique le service et la version uniquement.

## 4. Ajouter le secret la première fois

Dans Cloudflare, ouvrir **bike-weather-api-dev → Settings → Variables and Secrets → Add**. Choisir Production au sens du déploiement actif de ce Worker de développement. Sélectionner **Secret**, nom **HEIGIT_API_KEY**, puis coller la valeur depuis HeiGIT et déployer. Ne pas créer TEST_TOKEN. Les identifiants publics du projet Firebase Test sont déjà dans wrangler.toml.

Ne jamais placer de clé, jeton Firebase, fichier de compte de service ou mot de passe dans le dépôt, un script, une capture ou une commande. Les secrets existants sont normalement conservés aux déploiements suivants. Vérifier que les traces et journaux de requêtes restent désactivés.

## 5. Recette après chaque publication

Depuis PowerShell, tester le refus sans jeton, sans consommer d’appel HeiGIT.

```powershell
curl.exe -i -X POST https://bike-weather-api-dev.walid-kebbati.workers.dev/v1/check
```

**Attendu : HTTP 401.** Une réponse 200 à ce POST sans jeton impose de couper l’accès au relais et de vérifier le déploiement. Une simple visite de la racine en GET peut normalement répondre 200.

Installer Bike Weather Test 0.1.33 (code 39) en mise à jour sans désinstaller. Dans les réglages d’Aujourd’hui, vérifier Firebase App Check, puis le relais Cloudflare. Attendre « Relais autorisé · App Check validé ». Cela contrôle la présence du secret, sans valider sa valeur chez HeiGIT. Dans Trajet, rechercher Bezons puis La Défense, Puteaux. Vérifier la carte et la météo, environ 5,55 km et 17 min à 20 km/h pour les mêmes points. Relancer sans nouvelle saisie.

## 6. Modifier seul le Worker

| Fichier | Rôle |
|---|---|
| config.js | Seuils par opération. Modifier uniquement le bloc dev ou prod concerné. |
| worker.js | Compteur partagé et admission par IP. |
| api.js | Validation, requêtes HeiGIT et réponses GeoJSON. |
| auth.js | Contrôle des jetons via les clés publiques Firebase. |
| wrangler.toml | Nom du Worker, identifiants Firebase publics, filtre GATE, liaison BUDGET et migration. |
| test.mjs | Tests hors ligne avec Firebase et HeiGIT simulés. |
| package.json et package-lock.json | Dépendances et versions verrouillées. |

Exemple DEV uniquement, dans config.js, passer perIP de 6 à 10 sur la ligne route du bloc dev. Enregistrer, lancer test.bat, puis deploy-dev.bat et refaire la recette. Le nombre de scénarios varie avec ce seuil. Une modification de quota seule ne nécessite aucune compilation Android. Sauvegarder la modification dans Git après validation. Éviter les éditions concurrentes du code dans le tableau de bord.

**Limites DEV.** GATE filtre localement 45 demandes par IP en 60 secondes avant vérification Firebase. Pour les IP autorisées, les plafonds en mémoire sont de 15 recherches et 6 trajets par minute. Ils peuvent repartir à zéro au redémarrage de l’objet. Les réservations globales de ce Worker sont persistées sur des fenêtres glissantes de 60 secondes et 24 heures. Recherche 30 et 900, trajet 35 et 1 800. Les tentatives fournisseur échouées peuvent compter. Les Workers partagent les quotas de la clé HeiGIT si la même clé est utilisée. Le compteur dev ignore la consommation des autres clients. Surveiller les quotas HeiGIT, le temps CPU et les statistiques Cloudflare. Garder les offres gratuites et réexaminer les seuils avant diffusion.

## 7. Dépannage et retour arrière

| Symptôme | Action |
|---|---|
| node ou npm introuvable | Vérifier Node 24 ou 26 et le PATH, rouvrir le terminal. |
| Installation ou simulation en échec | Vérifier le dossier extrait, le réseau et la présence du verrou npm. Relancer installation.bat. Si workerd signale une DLL manquante, vérifier le redistribuable Microsoft Visual C++ x64. |
| Authentification Wrangler bloquée | Depuis le dossier, lancer les commandes de reconnexion ci-dessous et vérifier le compte. |
| 401 dans l’application | Vérifier l’autorisation du téléphone dans Firebase Test, la date du téléphone et les identifiants de wrangler.toml. |
| 403 ou page de connexion Web | Vérifier les règles Cloudflare Access. Un écran de connexion navigateur bloque le client Android. |
| 429 | Attendre la fin de la fenêtre applicable et contrôler les quotas sur les deux services. |
| 503 | Vérifier le nom du secret, les variables et les liaisons GATE et BUDGET. |
| 502 ou 504 | Vérifier le fournisseur, le secret HeiGIT et l’accès aux clés publiques Firebase. |
| Relais autorisé mais trajet impossible | Tester deux lieux publics différents. Vérifier les quotas et l’état de HeiGIT. |

```powershell
.\node_modules\.bin\wrangler.cmd login
.\node_modules\.bin\wrangler.cmd whoami
```

**Urgence.** Retirer HEIGIT_API_KEY du Worker dev et déployer la suppression pour arrêter ses nouveaux appels. Une clé exposée doit être régénérée chez HeiGIT et remplacée sur tous les Workers concernés. Révoquer un appareil dans Firebase Test → App Check → Gérer les jetons de débogage. Les jetons déjà émis peuvent rester valides jusqu’à expiration.

**Retour arrière.** Noter la dernière version fonctionnelle avant chaque modification. Utiliser Deployments dans Cloudflare pour revenir à une version compatible ou restaurer une copie validée du dossier, réinstaller et redéployer. Ne jamais supprimer le compteur ni inverser une migration de stockage à l’aveugle. Un retour du code ne restaure pas les données. Vérifier les secrets et refaire la recette.

## 8. Reprendre Android sur un autre PC

Garder le dépôt complet et les modifications locales tant qu’elles ne sont pas publiées. Installer Android Studio, le SDK 35 et un JDK compatible avec Gradle 8.11.1 (par exemple 17). Restaurer séparément les configurations Firebase Test dans src/debug/google-services.json et Production dans src/release/google-services.json. Conserver les clés de signature hors Git. Pour une mise à jour en place, le certificat doit être identique à celui de l’APK installé. Une nouvelle signature locale peut nécessiter une réinstallation avec perte des données de test et une nouvelle autorisation dans Firebase.

Depuis la racine du dépôt, sur develop, exécuter dans PowerShell :

```powershell
.\gradlew.bat -Parm64Only assembleDebug testDebugUnitTest
```

L’APK apparaît dans build/outputs/apk/debug. Si l’installation est nouvelle, filtrer Logcat avec `package:fr.bikeweather.debug message:"Enter this debug secret"` puis autoriser le jeton uniquement dans Firebase Test. Ne jamais publier cette variante sur Google Play. Le relais public et Play Integrity en distribution Play restent à valider séparément.

[Wrangler](https://developers.cloudflare.com/workers/wrangler/) · [Durable Objects](https://developers.cloudflare.com/durable-objects/platform/pricing/) · [App Check Debug](https://firebase.google.com/docs/app-check/android/debug-provider)
