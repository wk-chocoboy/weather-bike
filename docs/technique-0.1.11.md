# Bike Weather · Guide technique 0.1.11

## Une application Android native

**Bike Weather aide à choisir une tenue avant de partir à vélo.** Le téléphone récupère les prévisions, calcule les conseils et anime la carte. Aucun serveur propre au projet. Seul Trajet demande une clé personnelle dans la version standard. Les données fraîches et les fonds de carte dépendent de services externes.

| Élément | Choix en 0.1.11 | Pourquoi |
|---|---|---|
| Application | Kotlin 2.1.20 | Typage explicite des valeurs absentes, règles de calcul testables sans téléphone. |
| Interface | Jetpack Compose, Material 3, BOM 2025.04.01 | L’affichage suit les changements d’heure, de lieu et de profil. La BOM coordonne les versions des bibliothèques Compose. |
| Animation | Lottie Android 6.6.7 | Quatre fragments locaux forment un dessin vectoriel animé dans un Canvas Compose. |
| État et navigation | Une activité, Activity Compose 1.10.1, Lifecycle 2.8.7 | Un ViewModel partagé entre les quatre onglets. La navigation légère reste dans Compose. |
| Réseau | HttpsURLConnection, OkHttp 4.12.0, org.json | JSON texte pour la météo et le manifeste, OkHttp pour les tuiles et HeiGIT. Aucun serveur intermédiaire à exploiter. |
| Carte | MapLibre Android 11.13.5 | Caméra native, gestes et superposition des images météo au-dessus du fond OpenStreetMap. |
| Stockage | SharedPreferences et fichiers privés | Suffisant pour le dernier lieu, les réglages et des caches bornés. Aucun historique de déplacements à gérer. |
| Construction | Gradle 8.11.1, Android Gradle Plugin 8.9.2 | Le wrapper fixe la version de Gradle. Les scripts sont écrits en Groovy. |

### Comment circulent les informations

La structure suit une approche proche de MVVM. Les composants Compose affichent l’état, le ViewModel coordonne les données et des fonctions Kotlin isolent les calculs. Le radar gère aussi son animation et ses chargements dans les composants de l’écran.

1. **Aujourd’hui** — La tenue, la cycliste, la pluie et l’indice de qualité de l’air suivent le départ choisi.
2. **Trajet** — Deux adresses, un tracé vélo, trois points météo et une tenue associée à la durée calculée.
3. **Semaine** — La requête du lieu choisi fournit aussi sept jours de tendances. Toucher une ligne révèle le cumul, les rafales et le pic d’AQI si disponible.
4. **Radar** — RainViewer fournit les observations. Les projections courtes sont calculées sur le téléphone. Les modèles distribués par Open-Meteo fournissent les prévisions.

> **Identité de l’application** — Projet Gradle BikeWeather, identifiant Android `fr.bikeweather`, version 0.1.11, code 16. Android 8.0 minimum (API 26). Compilation et cible Android 15 (API 35). Aucun appel à un modèle OpenAI dans l’application.

## Où trouver chaque fichier

Le dépôt `wk-chocoboy/weather-bike` contient **un seul module Android à la racine**. Ouvrir le dossier qui contient `settings.gradle` dans Android Studio. Les fichiers Kotlin se trouvent sous un répertoire nommé `java`, convention acceptée par le plugin Android.

```text
weather-bike/
├── README.md, docs/                  Guides et historique
├── tools/ride/                       Sources des animations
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
    │   ├── java/fr/bikeweather/      15 fichiers ici et 5 au chapitre Trajet
    │   ├── res/                      Illustrations, vecteurs, règles XML
    │   └── assets/                   Notices MapLibre et ride/*.json
    ├── test/                         Tests locaux sur la JVM
    ├── androidTest/                  Tests sur appareil ou émulateur
    └── liveTest/                     Tests réseau sur activation
```

| Fichier Kotlin | Responsabilité | Repère de lecture |
|---|---|---|
| `MainActivity.kt` | Écrans, réglages et sélection horaire | App, Today, Outfit |
| `WeatherModel.kt` | État, localisation et rafraîchissement | select, load, loadAir, locate |
| `Weather.kt` | Requêtes et lecture des données météo | forecastUrl, parseForecast |
| `AirQuality.kt` | Indice européen, polluants et pics par jour | airUrl, parseAir, peak |
| `AirUi.kt` | Indicateurs et graphique interactif | Indicators, AirCard, AirDetail |
| `Week.kt` | Comparaison des sept jours et détails | Week, DayRow, TemperatureBand |
| `Ride.kt` | Vent apparent, confort, couches et alertes | outfit, recommend |
| `RideScene.kt` | Choix et assemblage des calques | scene, json |
| `AnimatedRide.kt` | Pédalage, cache et transitions | rememberRideDrawable |
| `Radar.kt` | Frise, animation, carte et zoom | Radar, RainMap |
| `RadarData.kt` | Quota, cache et chargement des images | regional, local, estimate |
| `Nowcast.kt` | Frises et mouvement des échos | RadarWindow, RadarPatch |
| `RainForecast.kt` | Grille régionale et créneaux de pluie | Area, RainGrid, parseGrid |
| `Arome.kt` | Grille fine et cumuls natifs | quarter, hour, applyTo |
| `RainImage.kt` | Couleurs, interpolation et transparence | rainColor, pixels |

Sous `res/`, `drawable-nodpi/` contient les PNG, `drawable/` les vecteurs et `xml/data_rules.xml` les exclusions de sauvegarde.

Les dossiers `build/`, `.gradle/` et `.kotlin/` et le fichier `local.properties` restent locaux.

## Aujourd’hui · du départ à la tenue

### Suivre un cas concret dans le code

À **8 h 45**, pour un trajet de **30 minutes**, la veste de pluie peut apparaître dans « À emporter » alors que l’écran indique un faible risque de pluie entre 8 et 9 h. Voici le chemin à suivre pour comprendre cet écart.

1. `Weather.kt` demande les conditions actuelles, une heure passée et 26 horaires. `parseForecast` retient jusqu’à 24 heures à partir du créneau courant. Le cumul de 8 à 9 h provient de la ligne horodatée **9 h**.
2. `MainActivity.kt` conserve le choix de l’utilisateur. La valeur interne 0 suit « Maintenant ». Une heure future garde son instant Unix. Le cadre noir reste fixe et la partie du texte qui le traverse est redessinée en clair.
3. Dans `Ride.kt`, `Forecast.outfit` fixe l’arrivée à 9 h 15. Le créneau de 9 h est donc inclus. Pour une arrivée à 9 h pile, ce créneau serait exclu.
4. `recommend` choisit la tenue au départ puis tient compte de l’évolution prévue. Un risque de 40 % signalé uniquement à 9 h peut ajouter l’imperméable au sac. Le résultat `Advice` regroupe le confort, le vent apparent, les listes `wear`, `pack`, `optional` et les explications.
5. Le composant `Outfit` illustre les pièces principales et liste les autres en texte. Les seuils restent dans `Ride.kt`. Le radar a sa propre sélection temporelle.

### Tendance sur sept jours

Dans la même requête, `parseDays` lit les données `daily` d’Open-Meteo. `Week.kt` compare les températures minimales et maximales arrondies sur une échelle commune. Le risque indiqué est la probabilité horaire maximale de précipitations. Le cumul couvre la journée entière, y compris les heures passées. Le vent maximal à 10 m et les rafales sont distincts.

La fenêtre va d’aujourd’hui à J+6 dans le fuseau du lieu. Une date passée disparaît au changement de jour. Les doublons sont filtrés, un tiret indique une valeur absente et un message signale une semaine incomplète. L’ancien cache horaire reste lisible et déclenche une actualisation si les jours manquent.

### État, fraîcheur et données absentes

| Situation | Comportement |
|---|---|
| Changement de ville | WeatherModel invalide la fiche précédente et annule le chargement en cours lorsqu’il relance la météo. |
| Reprise de l’application | Le ViewModel conserve son état lors d’une rotation. Les préférences permettent de retrouver les réglages après redémarrage. |
| Météo ancienne | Vérification à la minute au premier plan. Actualisation après 30 min. Cache relu jusqu’à 6 h si la période reste exploitable. Une réponse HTTP 429 impose 30 min d’attente dans le ViewModel. |
| Champ manquant | Sans température, la tenue est indisponible. Sans vent, aucune plage de vent apparent. Un risque de pluie absent est signalé. |

> Les horodatages sont des **secondes Unix**. La conversion en heure locale utilise le fuseau du lieu. Les calculs vestimentaires restent indicatifs et portent sur le point de départ. Le téléphone ne connaît ni l’itinéraire ni le cap.

## Comment fonctionne le radar

### Trois vues à pas fixe

| Vue | De la première à la dernière image | Pas et nombre de positions |
|---|---|---|
| 30 min | −5 min à +30 min, vue initiale | 5 min · 8 positions |
| 1 h | −10 min à +1 h | 10 min · 8 positions |
| 24 h | −1 h à +24 h | 1 h · 26 positions |

Dans `Nowcast.kt`, la position 1 correspond à « Maintenant » et la position 0 au cran précédent. À l’ouverture et au changement de vue, la lecture démarre à 1. Après la dernière image, elle revient à 0, puis repasse à 1. L’heure de départ choisie dans Aujourd’hui est indépendante du radar.

`Radar.kt` affiche l’heure, le décalage et le compteur sous la barre. Chaque image reste 950 ms à l’écran, la dernière 1,8 s. Déplacer le curseur suspend la lecture. Une pause manuelle reste active après un passage en arrière-plan.

### Comment lire les images

- **Observation** — sur les vues courtes, les tuiles RainViewer portent l’heure exacte du cran. Une zone transparente peut être hors couverture.
- **Extrapolation** — deux extraits distants de 10 min servent à mesurer le déplacement local. Un écho est déplacé à vitesse constante jusqu’à 20 min après la dernière observation, retard inclus. Une mesure incertaine est écartée.
- **Estimation à 5 ou 10 min** — l’application interpole les intensités entre les milieux des quarts d’heure voisins. AROME-PI complète la grille régionale. Le pas d’affichage diffère de la fréquence des données.
- **Modèle horaire** — pour la vue 24 h, `Arome.kt` utilise les heures entières AROME HD et `RainForecast.kt` complète les lacunes avec la grille régionale. À 14 h 37, le cran +24 h affiche le cumul de demain entre 14 h et 15 h.

### Du chiffre à la carte

- `RainForecast.kt` choisit la grille selon l’étendue visible, avec un espacement de 4, 12, 36 ou 108 km. Les coordonnées suivent la projection Web Mercator.
- `RainImage.kt` produit une image de 225 × 225 pixels. Un cumul de 0,3 mm en 15 min correspond à une intensité moyenne de 1,2 mm/h. Le repère indique une intensité estimée sur les vues courtes et un cumul sur la vue 24 h. Le brun signale les lacunes.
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
| 59 tests JVM | 8 trajet, 12 météo et vent, 3 scènes, 5 air, 7 tenues, 4 semaine, 10 grille régionale, 3 AROME, 7 radar. | `testDebugUnitTest` |
| 9 tests Android | Accueil, profil, radar, semaine, tenue, AQI, Lottie, accès Trajet et clé locale. | `assembleDebugAndroidTest` compile. `connectedDebugAndroidTest` exécute sur un appareil ou émulateur avec Platform-Tools. |
| 11 tests réseau | Météo, AQI, scènes, carte, grilles, historique, adresses et itinéraire vélo. | Activation volontaire avec `-PliveApis`. Choisir un test ciblé pour préserver les quotas. |

```sh
./gradlew -PliveApis testDebugUnitTest --tests '*LiveApiTest.bezons' --tests '*LiveApiTest.airBezons'
./gradlew -I gradle/compact.gradle assembleRelease
```

**Bilan de la 0.1.11** — version validée sur téléphone, 59 tests JVM réussis et analyse Android sans anomalie. Les tests Android ont été compilés sans exécution instrumentée. Le classeur `BikeWeather-0.1.11-UAT.xlsx` distingue la validation globale des résultats détaillés.

### Diffuser un essai personnel

La première commande vérifie la météo et la qualité de l’air à Bezons. La seconde commande produit `build/outputs/apk/release/BikeWeather-release.apk` pour ARM64 uniquement, avec réduction du code et des ressources. Le script de test emploie la clé locale de débogage. Pour mettre à jour une installation, conserver le même identifiant et la même signature avec un code de version adapté. Une nouvelle machine peut créer une clé différente. L’archive des sources ne contient aucune clé privée.

## Réseau, maintenance et limites

### Que transmet l’application ?

| Service | Données et rôle |
|---|---|
| `api.heigit.org` | Recherches de lieux et coordonnées du départ et de l’arrivée. Clé dans l’en-tête HTTPS. |
| `geocoding-api.open-meteo.com` | Recherche du nom de ville via `/v1/search`, jusqu’à huit réponses en français, données GeoNames. |
| `air-quality-api.open-meteo.com` | Coordonnées du lieu via `/v1/air-quality`. Indice européen, sous-indices et concentrations horaires. |
| `api.open-meteo.com` | Coordonnées du lieu, des trois points du trajet ou des grilles via `/v1/forecast`. Sélection automatique pour la fiche, modèles Météo-France disponibles pour la carte locale. |
| `api.rainviewer.com` | Manifeste public `/public/weather-maps.json`. |
| `tilecache.rainviewer.com` et `tile.openstreetmap.org` | Indices des tuiles du radar et du fond de carte. Ils renseignent les fournisseurs sur la zone consultée. |

Les appels bloquants sont déportés sur Dispatchers.IO avec les coroutines Kotlin. Les calculs de mouvement et d’image utilisent Dispatchers.Default.

Le manifeste autorise Internet et la position approximative. La recherche manuelle fonctionne sans autorisation de localisation. Sur demande, Android fournit une position réseau arrondie au centième de degré par l’application. L’écoute s’arrête à la réception, après 12 s ou à la pause. La sauvegarde Android est désactivée. Les préférences et fichiers restent dans l’espace privé de l’application.

### Où intervenir pour une évolution ?

| Besoin | Premier point de contrôle |
|---|---|
| Changer un seuil | Modifier `Ride.kt`, vérifier les deux côtés du seuil dans `OutfitTest.kt`, actualiser la fiche des tenues. |
| Ajouter un réglage | Adapter `Ride`, `Settings` et `WeatherModel`. Préserver l’ordre de l’énumération Effort stockée par indice. Tester la reprise des préférences. |
| Corriger une heure ou un cumul | Contrôler le fuseau et la fin d’intervalle dans `WeatherTest.kt`, `WeekTest.kt`, `RainForecastTest.kt` et `AromeTest.kt`. |
| Modifier le radar | Vérifier les dates dans `NowcastTest.kt`, puis sur téléphone le changement de source, le zoom, le retour arrière et une coupure réseau. |

### Avant toute commercialisation

Revoir les conditions et crédits de HeiGIT, de CAMS, d’Open-Meteo, RainViewer, OpenStreetMap et MapLibre. Le premier chargement complet de la carte peut demander 506 points. Le limiteur interne réserve au plus 590 points cartographiques sur 61 s. Les quotas réels et les droits commerciaux restent à confirmer. Préparer également une signature de production, la politique de confidentialité et des essais sur plusieurs appareils.

**Pour poursuivre** — [Règles de tenue 0.1.7](tenues-0.1.7.md) et [guide des données 0.1.6](guide-0.1.6.md). Les règles vestimentaires de la 0.1.7 restent applicables. La maquette HTML et les notes initiales du README sont des références historiques.

## Qualité de l’air et risque de pluie

### Lire les deux indicateurs

À côté de la cycliste, toucher **Pluie** fait défiler la page jusqu’aux deux cartes sous la tenue. La carte de pluie ouvre le radar, qui démarre toujours à Maintenant. Toucher **AQI** ouvre directement la fiche de qualité de l’air. Une barre du graphique sélectionne le même départ que le bandeau horaire. La tenue se recalcule pour ce départ, indépendamment du niveau de pollution.

| Pour un départ à 15 h | Donnée affichée |
|---|---|
| Air | Indice européen prévu à 15 h. La jointure avec la météo utilise le même instant Unix. |
| Pluie | Probabilité en % et cumul en mm entre 15 h et 16 h. Open-Meteo les horodate à 16 h. |
| Semaine | Maximum des indices du jour civil local, heures passées comprises. En cas d’égalité, l’application retient la première heure. |

### De la prévision au conseil

[Open-Meteo Air Quality](https://open-meteo.com/en/docs/air-quality-api) distribue les prévisions régionales de CAMS ENSEMBLE et CAMS Global. `AirQuality.kt` demande quatre jours avec `forecast_days=4`, `timezone=auto` et `timeformat=unixtime`. L’indice européen `european_aqi` est arrondi à l’entier le plus proche. La pollution peut varier à l’échelle de la rue.

| Indice | Qualité de l’air | Conseil vélo de l’application |
|---|---|---|
| 0 à 20 | Bonne | Profiter des pistes éloignées du trafic. |
| 21 à 40 | Correcte | Privilégier les rues peu fréquentées. |
| 41 à 60 | Moyenne | Modérer l’effort en cas de sensibilité. |
| 61 à 80 | Mauvaise | Réduire les efforts intenses et comparer les horaires. |
| 81 à 100 | Très mauvaise | Éviter les efforts intenses dehors. |
| Dès 101 | Extrêmement mauvaise | Reporter si possible et suivre les recommandations locales. |

`AirUi.kt` affiche les concentrations de PM₂,₅, PM₁₀, NO₂, O₃ et SO₂ en µg/m³. Un polluant est dominant lorsque son sous-indice arrondi égale l’indice global arrondi. Plusieurs peuvent être affichés. À Bezons, lors du test du 21 décembre 2026 à 15 h locales, le NO₂ valait 15,9 µg/m³ avec un sous-indice de 28. L’application indiquait **AQI 28 · Correcte**.

### Données absentes et cache

Dans Semaine, un astérisque indique une journée partielle. `peak` tient compte des journées de 23 ou 25 heures. Un tiret indique une valeur indisponible. Les trois derniers jours de la semaine restent sans indice. Aucun créneau manquant n’est interpolé.

`WeatherModel.kt` charge l’air séparément. Le cache est vérifié à chaque chargement météo et renouvelé après une heure ou sur demande. En cas de panne, l’application signale le cache et accepte une réponse datant de six heures au plus. Une erreur HTTP 429 impose 30 minutes d’attente. Changer de lieu efface les anciennes données. La météo et la tenue restent utilisables si le service d’air échoue.

## La cycliste animée

### Du créneau horaire au dessin

Dans Aujourd’hui, `MainActivity.kt` transmet à `AnimatedRide.kt` les conditions du départ, la tenue calculée et l’illustration de secours. `RideScene.kt` choisit quatre fragments parmi les 41 fichiers JSON de `src/main/assets/ride/`. L’animation utilise les prévisions déjà chargées. Elle ne demande aucun appel réseau supplémentaire.

| Fragment | Règle de sélection |
|---|---|
| Haut · 6 dessins | La liste « À porter » donne la priorité à l’imperméable, puis au coupe-vent, au maillot isolant et au maillot léger avec ou sans manchettes. Le haut à manches longues complète les cas restants. |
| Bas · 5 dessins | Surpantalon, collant, short avec ou sans jambières, sinon pantalon. Les éléments « À emporter » et « Facultatif » restent dans les conseils. |
| Effets · 12 fichiers | Trois niveaux de vent et quatre niveaux de pluie. Le vent passe au niveau intermédiaire dès 15 km/h ou 30 km/h en rafales, au niveau fort dès 25 ou 45 km/h respectivement. |
| Ciel · 18 fichiers | Trois niveaux de vent et six états du ciel. De jour et sans pluie, les seuils de couverture nuageuse sont 15, 48 et 75 %. Si `cloud_cover` manque, le code météo donne une approximation. |

La pluie dépend des précipitations constatées ou prévues, indépendamment du pourcentage de risque. Pour un créneau pluvieux, les seuils de cumul horaire sont 1 et 4 mm. Les codes météo 55, 63 ou 81 donnent au moins le niveau intermédiaire, 65 ou 82 le niveau fort. Les codes neige 71 à 77, 85 et 86 coupent les traits de pluie. Le vent est symbolique, le cap du vélo étant inconnu.

### Passage d’une heure à la suivante

Dans la première 0.1.10 (code 14), chaque changement de scène recréait l’état du dessin. L’illustration fixe pouvait apparaître pendant une image entre deux scènes. Le code 15 conserve l’état et ne relance que le chargement.

- Une horloge commune parcourt la boucle de 60 images en deux secondes. La scène précédente reste animée pendant la préparation de la suivante.
- Le dernier choix annule le chargement précédent. Les trois derniers dessins restent en mémoire sur cet écran pour faciliter les allers-retours.
- L’illustration fixe reste disponible au premier chargement, en cas d’erreur ou si la tenue est indisponible.

### Vérifications et limites

Le test manuel sur téléphone a confirmé la disparition des saccades. Le contrôle de structure a vérifié 720 assemblages de calques. `RideTransitionTest` simule deux changements rapides et une réponse tardive. Pour essayer les 24 départs avec la météo réelle de Marseille, lancer `./gradlew -PliveApis testDebugUnitTest --tests '*LiveRideTest.departures'`.

Les sources graphiques et les instructions de génération figurent dans `tools/ride/`. Les accessoires détaillés, la neige et le décor de nuit restent à compléter. Le ciel tient déjà compte du jour et de la nuit.

## Trajet · du tracé au conseil

### Où intervenir ?

| Fichier Kotlin | Responsabilité | Repère de lecture |
|---|---|---|
| `TripDialogs.kt` | Saisie masquée de la clé et choix des lieux | KeyDialog, AddressDialog |
| `TripModel.kt` | Stockage chiffré, requêtes, erreurs et renouvellement météo | TripKey, calculate, refresh |
| `Trip.kt` | Adresses, géométrie, météo et heures de passage | Ors, CycleRoute, planTrip |
| `TripMap.kt` | Carte, zoom, marqueurs et recentrage | TripMap, tripStyle |
| `TripScreen.kt` | Édition, météo aux trois points et tenue | TripScreen, TripConditions |

### Comment le calcul fonctionne

1. **Choisir les lieux.** Une validation lance une recherche Pelias sur `/pelias/v1/search` avec six résultats au maximum. Le lieu d’Aujourd’hui est un raccourci approximatif. Une adresse précise améliore le choix du départ.
2. **Tracer le parcours.** Le profil `cycling-regular` reçoit les coordonnées dans l’ordre longitude, latitude. La réponse GeoJSON fournit la longueur en mètres et les sommets du tracé. Le point médian est interpolé à mi-distance cumulée des segments. Inverser les lieux impose un nouveau calcul.
3. **Estimer les heures.** La durée en minutes vaut 60 fois la distance en km divisée par la vitesse en km/h, arrondie au supérieur. L’heure de passage au milieu ajoute la moitié de cette durée, arrondie à la minute la plus proche. Les feux et le dénivelé ne sont pas modélisés.
4. **Associer la météo.** Une requête groupée envoie trois coordonnées arrondies au millième de degré. Pour chaque instant, la série locale fournit l’intervalle horaire correspondant. L’affichage suit le fuseau du départ. Le milieu et l’arrivée complètent la tenue calculée avec `recommend` dans `Ride.kt`.
5. **Réutiliser le tracé.** La vitesse, l’effort et la sensibilité sont communs aux deux écrans. La durée automatique reste propre à Trajet. La météo est actualisée à l’écran après 30 minutes ou au changement d’heure. Le tracé et les adresses restent en mémoire pendant la session.

### Validation et limites

Le 21 décembre 2026, l’itinéraire Hôtel de ville de Bezons → Grande Arche de la Défense mesurait **5 522,9 m**. À 20 km/h, le départ à 17 h 50 donnait un passage à 17 h 59 et une arrivée à 18 h 07. Les 24 départs et cinq vitesses ont produit 120 conseils. La pluie reste possible entre les trois points.

Avec `ORS_API_KEY` autorisée pour `api.heigit.org`, lancer `./gradlew -PliveApis testDebugUnitTest --tests '*LiveTripTest'`. Sans clé, le test du routage est ignoré. La version standard ne contient aucune clé. Le paquet personnel doit rester privé et hors de Git.
