# Bike Weather · Guide technique 0.1.7

## Une application Android native

**Bike Weather aide à choisir une tenue avant de partir à vélo.** Le téléphone récupère les prévisions, calcule les conseils et anime la carte. Il n’y a ni serveur propre au projet ni compte utilisateur. Les données fraîches et les fonds de carte dépendent de services externes.

| Élément | Choix en 0.1.7 | Pourquoi |
|---|---|---|
| Application | Kotlin 2.1.20 | Typage explicite des valeurs absentes, règles de calcul testables sans téléphone. |
| Interface | Jetpack Compose, Material 3, BOM 2025.04.01 | L’affichage suit les changements d’heure, de lieu et de profil. La BOM coordonne les versions des bibliothèques Compose. |
| État et navigation | Une activité, Activity Compose 1.10.1, Lifecycle 2.8.7 | Un ViewModel partagé entre les deux onglets. La navigation légère reste dans Compose. |
| Réseau | HttpsURLConnection, OkHttp 4.12.0, org.json | JSON texte pour la météo et le manifeste, clients OkHttp pour les tuiles. Aucun serveur intermédiaire à exploiter. |
| Carte | MapLibre Android 11.13.5 | Caméra native, gestes et superposition des images météo au-dessus du fond OpenStreetMap. |
| Stockage | SharedPreferences et fichiers privés | Suffisant pour le dernier lieu, les réglages et des caches bornés. Aucun historique de déplacements à gérer. |
| Construction | Gradle 8.11.1, Android Gradle Plugin 8.9.2 | Le wrapper fixe la version de Gradle. Les scripts sont écrits en Groovy. |

### Comment circulent les informations

La structure suit une approche proche de MVVM. Les composants Compose affichent l’état, le ViewModel coordonne les données et des fonctions Kotlin isolent les calculs. Le radar gère aussi son animation et ses chargements dans les composants de l’écran.

1. **Lieu** — L’utilisateur cherche une ville ou demande une position approximative au téléphone.
2. **Aujourd’hui** — Les données Open-Meteo deviennent des créneaux horaires. Le profil et les créneaux du trajet alimentent les trois groupes de vêtements.
3. **Radar** — RainViewer fournit les observations. Les projections courtes sont calculées sur le téléphone. Les modèles distribués par Open-Meteo fournissent les prévisions.

> **Identité de l’application** — Projet Gradle BikeWeather, identifiant Android `fr.bikeweather`, version 0.1.7, code 8. Android 8.0 minimum (API 26). Compilation et cible Android 15 (API 35). Aucun appel à un modèle OpenAI dans l’application.

## Où trouver chaque fichier

Le dépôt `wk-chocoboy/weather-bike` contient **un seul module Android à la racine**. Ouvrir le dossier qui contient `settings.gradle` dans Android Studio. Les fichiers Kotlin se trouvent sous un répertoire nommé `java`, convention acceptée par le plugin Android.

```text
weather-bike/
├── README.md, docs/                  Guides et historique
├── maquette.html                     Prototype autonome
├── settings.gradle, build.gradle      Dépôts, plugins, versions
├── gradle.properties                 AndroidX et ressources de compilation
├── gradlew, gradlew.bat              Lanceurs Linux/macOS et Windows
├── gradle/
│   ├── wrapper/                      Lanceur JAR et distribution Gradle
│   └── compact.gradle                Variante ARM64 de test
└── src/
    ├── main/
    │   ├── AndroidManifest.xml       Activité et autorisations
    │   ├── java/fr/bikeweather/      Les dix fichiers ci-dessous
    │   ├── res/                      Illustrations, vecteurs, règles XML
    │   └── assets/                   Notices MapLibre
    ├── test/                         Tests locaux sur la JVM
    ├── androidTest/                  Tests sur appareil ou émulateur
    └── liveTest/                     Tests réseau sur activation
```

| Fichier Kotlin | Responsabilité | Repère de lecture |
|---|---|---|
| `MainActivity.kt` | Écrans, réglages et sélection horaire | App, Today, Outfit |
| `WeatherModel.kt` | État, localisation et rafraîchissement | select, load, locate |
| `Weather.kt` | Requêtes et lecture des données météo | forecastUrl, parseForecast |
| `Ride.kt` | Vent apparent, confort, couches et alertes | outfit, recommend |
| `Radar.kt` | Frise, animation, carte et zoom | Radar, RainMap |
| `RadarData.kt` | Quota, cache et chargement des images | regional, local, estimate |
| `Nowcast.kt` | Fenêtre 2 h et mouvement des échos | twoHours, RadarPatch |
| `RainForecast.kt` | Grille régionale et créneaux de pluie | Area, RainGrid, parseGrid |
| `Arome.kt` | Grille fine et passage au pas horaire | AromeBox, frames, applyTo |
| `RainImage.kt` | Couleurs, interpolation et transparence | rainColor, pixels |

Sous `res/`, `drawable-nodpi/` contient les PNG, `drawable/` les vecteurs et `xml/data_rules.xml` les exclusions de sauvegarde.

Les dossiers `build/`, `.gradle/` et `.kotlin/` sont générés localement. Le fichier `local.properties` peut contenir le chemin du SDK sur une machine. Ces éléments sont exclus de l’archive des sources.

## Du départ sélectionné à la tenue

### Suivre un cas concret dans le code

À **8 h 45**, pour un trajet de **30 minutes**, la veste de pluie peut apparaître dans « À emporter » alors que l’écran indique un faible risque de pluie entre 8 et 9 h. Voici le chemin à suivre pour comprendre cet écart.

1. `Weather.kt` demande les conditions actuelles, une heure passée et 26 horaires. `parseForecast` retient jusqu’à 24 heures à partir du créneau courant. Le cumul de 8 à 9 h provient de la ligne horodatée **9 h**.
2. `MainActivity.kt` conserve le choix de l’utilisateur. La valeur interne 0 suit « Maintenant ». Une heure future garde son instant Unix. Le cadre noir reste fixe et la partie du texte qui le traverse est redessinée en clair.
3. Dans `Ride.kt`, `Forecast.outfit` fixe l’arrivée à 9 h 15. Le créneau de 9 h est donc inclus. Pour une arrivée à 9 h pile, ce créneau serait exclu.
4. `recommend` choisit la tenue au départ puis tient compte de l’évolution prévue. Un risque de 40 % signalé uniquement à 9 h peut ajouter l’imperméable au sac. Le résultat `Advice` regroupe le confort, le vent apparent, les listes `wear`, `pack`, `optional` et les explications.
5. Le composant `Outfit` illustre les pièces principales et liste les autres en texte. Les seuils restent dans `Ride.kt`. Le radar a sa propre sélection temporelle.

### État, fraîcheur et données absentes

| Situation | Comportement |
|---|---|
| Changement de ville | WeatherModel invalide la fiche précédente et annule le chargement en cours lorsqu’il relance la météo. |
| Reprise de l’application | Le ViewModel conserve son état lors d’une rotation. Les préférences permettent de retrouver les réglages après redémarrage. |
| Météo ancienne | Vérification à la minute au premier plan. Actualisation après 30 min. Cache relu jusqu’à 6 h si la période reste exploitable. Une réponse HTTP 429 impose 30 min d’attente dans le ViewModel. |
| Champ manquant | Sans température, la tenue est indisponible. Sans vent, aucune plage de vent apparent. Un risque de pluie absent est signalé. |

> Les horodatages sont des **secondes Unix**. La conversion en heure locale utilise le fuseau du lieu. Les calculs vestimentaires restent indicatifs et portent sur le point de départ. Le téléphone ne connaît ni l’itinéraire ni le cap.

## Comment fonctionne le radar

### Deux fenêtres, trois types d’images

| Image | Source et traitement | Limite à connaître |
|---|---|---|
| Observée | RainViewer fournit des tuiles PNG de 512 px. Le manifeste est filtré par hôte, chemin et date. | Retard de publication possible. Une zone transparente peut être hors couverture. |
| Extrapolée | Le téléphone compare deux extraits distants de 10 min. Il translate la dernière image à +10 et +20 min si les échos concordent. | Le délai part de la dernière observation. La projection ne simule ni la formation ni la disparition de pluie. |
| Prévue | Grille régionale de 9 × 9 points, complétée si possible par 25 × 17 points AROME à 0,01°. | La grille fine se concentre autour du départ. Le zoom agrandit l’image sans créer de mesures. |

**Vue 2 h.** La frise couvre une heure de part et d’autre de maintenant. Dans `Nowcast.kt`, chaque extrait mesure 192 × 192 pixels au zoom 7. Le mouvement est estimé par corrélation des opacités au centre. Si le score ne dépasse pas 0,65 ou si les échos sont trop uniformes, l’extrapolation est omise. Les cumuls suivants sont affichés par quarts d’heure.

**Vue 24 h.** `Arome.kt` utilise les quarts d’heure disponibles d’AROME-PI puis les heures d’AROME HD. Une heure incomplète provoque la bascule horaire pour éviter de fractionner un cumul. Faute de couverture HD exploitable, la grille régionale reste disponible. La vue termine la dernière heure entamée.

### Du chiffre à la carte

- `RainForecast.kt` choisit la grille selon l’étendue visible, avec un espacement de 4, 12, 36 ou 108 km. Les coordonnées suivent la projection Web Mercator.
- `RainImage.kt` produit une image de 225 × 225 pixels. Un cumul de 0,3 mm en 15 min correspond à une intensité moyenne de 1,2 mm/h. Les couleurs utilisent l’intensité, le repère affiche le cumul. Le brun signale les lacunes.
- `Radar.kt` garde la caméra MapLibre pendant la lecture. Il change la couche météo et libère la vue native à sa sortie. Les gestes de zoom déclenchent un délai de 450 ms avant le chargement d’une grille élargie.

> La dernière grille HD est conservée au plus 3 h en cache privé. Les grilles régionales en mémoire suivent le quart d’heure courant. Une actualisation du téléphone ne garantit pas une nouvelle simulation.

## Compiler, tester et installer

### Préparer le poste

Ouvrir la racine du projet dans Android Studio ou utiliser le terminal. L’environnement testé utilise **OpenJDK 21**, Android SDK Platform 35 et Build Tools 35.0.0. Les cibles de compilation Java et Kotlin sont réglées sur 17. Définir `JAVA_HOME` et `ANDROID_HOME` selon le poste. Sur le cloud de développement existant, le script Bash `source /workspace/android-build/env` configure ces chemins.

Utiliser le wrapper fourni depuis la racine. Sous Windows, remplacer `./gradlew` par `.\gradlew.bat`. Le premier téléchargement requiert les dépôts Gradle, Google et Maven Central. L’option `--offline` convient seulement avec un cache complet.

```sh
./gradlew --version
./gradlew testDebugUnitTest lintDebug assembleDebugAndroidTest
./gradlew assembleDebug
```

L’APK de débogage est produit dans `build/outputs/apk/debug/BikeWeather-debug.apk`. Les rapports se trouvent sous `build/reports/`, notamment `tests/testDebugUnitTest/index.html` et `lint-results-debug.html`.

### Choisir le bon contrôle

| Suite | Portée | Lancement |
|---|---|---|
| 35 tests JVM | 11 météo et vent, 7 tenues, 9 prévisions régionales, 3 AROME, 5 extrapolation. | `testDebugUnitTest` |
| 4 tests Android | Premier lancement, préférences, choix du radar, défilement et tenue. | `assembleDebugAndroidTest` compile. `connectedDebugAndroidTest` exécute sur un appareil ou émulateur avec Platform-Tools. |
| 7 tests réseau | Trois villes, carte de base, grilles régionale et HD, historique radar. | Activation volontaire avec `-PliveApis`. Choisir un test ciblé pour préserver les quotas. |

```sh
./gradlew -PliveApis testDebugUnitTest --tests '*LiveApiTest.bezons'
./gradlew -I gradle/compact.gradle assembleRelease
```

### Diffuser un essai personnel

La seconde commande produit `build/outputs/apk/release/BikeWeather-release.apk` pour ARM64 uniquement, avec réduction du code et des ressources. Le script de test emploie la clé locale de débogage. Pour mettre à jour une installation, conserver le même identifiant et la même signature avec un code de version adapté. Une nouvelle machine peut créer une clé différente. L’archive des sources ne contient aucune clé privée.

## Réseau, maintenance et limites

### Que transmet l’application ?

| Service | Données et rôle |
|---|---|
| `geocoding-api.open-meteo.com` | Recherche du nom de ville via `/v1/search`, jusqu’à six réponses en français, données GeoNames. |
| `api.open-meteo.com` | Coordonnées du départ ou des grilles via `/v1/forecast`. Sélection automatique pour la fiche, modèles Météo-France disponibles pour la carte locale. |
| `api.rainviewer.com` | Manifeste public `/public/weather-maps.json`. |
| `tilecache.rainviewer.com` et `tile.openstreetmap.org` | Indices des tuiles du radar et du fond de carte. Ils renseignent les fournisseurs sur la zone consultée. |

Les appels bloquants sont déportés sur Dispatchers.IO avec les coroutines Kotlin. Les calculs de mouvement et d’image utilisent Dispatchers.Default.

Le manifeste autorise Internet et la position approximative. La recherche manuelle fonctionne sans autorisation de localisation. Sur demande, Android fournit une position réseau arrondie au centième de degré par l’application. L’écoute s’arrête à la réception, après 12 s ou à la pause. La sauvegarde Android est désactivée. Les préférences et fichiers restent dans l’espace privé de l’application.

### Où intervenir pour une évolution ?

| Besoin | Premier point de contrôle |
|---|---|
| Changer un seuil | Modifier `Ride.kt`, vérifier les deux côtés du seuil dans `OutfitTest.kt`, actualiser la fiche des tenues. |
| Ajouter un réglage | Adapter `Ride`, `Settings` et `WeatherModel`. Préserver l’ordre de l’énumération Effort stockée par indice. Tester la reprise des préférences. |
| Corriger une heure ou un cumul | Contrôler le fuseau et la fin d’intervalle dans `WeatherTest.kt`, `RainForecastTest.kt` et `AromeTest.kt`. |
| Modifier l’animation | Vérifier les dates dans `NowcastTest.kt`, puis sur téléphone le changement de source, le zoom, le retour arrière et une coupure réseau. |

### Avant toute commercialisation

Revoir les conditions et crédits d’Open-Meteo, RainViewer, OpenStreetMap et MapLibre. Le premier chargement complet de la carte peut demander 506 points. Le limiteur interne réserve au plus 590 points cartographiques sur 61 s. Les quotas réels et les droits commerciaux restent à confirmer. Préparer également une signature de production, la politique de confidentialité et des essais sur plusieurs appareils.

**Pour poursuivre** — [Règles de tenue 0.1.7](tenues-0.1.7.md) et [guide des données 0.1.6](guide-0.1.6.md). Pour les vêtements, la fiche 0.1.7 remplace les anciennes règles. La maquette HTML et les notes initiales du README sont des références historiques.
