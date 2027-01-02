# Bike Weather · Android 0.1.38

**Version validée sur develop · code 44.** Bike Weather aide à choisir une heure de départ, préparer un trajet et adapter sa tenue aux prévisions.

| Variante | Destination | État |
|---|---|---|
| Bike Weather Test · Debug | Firebase Test et Worker DEV | V13 ARM64 validée sur téléphone. Diagnostics et compteur API disponibles. |
| Bike Weather · Release | Firebase Production et Worker PROD | Bundle 44 à signer sous Windows avant le test interne. |

**Android 16 (API 36), minimum Android 8 (API 26).** Bike Weather propose le français et l’anglais, avec l’anglais comme langue de repli. Dès Android 13, la langue se choisit aussi dans les paramètres de l’application. Les unités restent métriques.

**Options de test.** Seul l’APK Bike Weather Test affiche les compteurs API et les vérifications manuelles Firebase et Cloudflare. La piste interne Google Play utilise la Release, sans ces commandes.

La navigation regroupe **Aujourd’hui**, **Trajet** et **Quand rouler ?**. Ce dernier onglet permet de comparer les prochaines 24 h ou de choisir une journée de la semaine.

- [Recette et contrôles restants](docs/recette-0.1.38.md)
- [Suivi Excel · onglet Android 0.1.38](docs/BikeWeather-0.1.38-UAT.xlsx)
- [Audit et suivi des douze corrections](AUDIT_REPORT.md)
- [Architecture réseau, données et quotas](docs/architecture-reseau.md)
- [Régénérer l’AAB sous PowerShell et créer une release Google Play](docs/signature-android.md)
- [Maintenance DEV](backend/dev/README.md) · [Déploiement PROD](backend/dev/DEPLOIEMENT-PROD.md)

### Version 0.1.38 · V13

La navigation suit l’ordre **Aujourd’hui → Quand rouler ? → Trajet**. Quand rouler ? ouvre la semaine. Sélectionner un jour ou les prochaines 24 h pour comparer les départs avec le même graphique que sur Aujourd’hui. Les filtres **Biking Score, pluie, vent et AQI** conservent l’heure sélectionnée.

Sur Aujourd’hui, la recommandation précède les boutons de partage et de planification. La ligne vitesse, effort et durée disparaît. Ces paramètres restent modifiables dans les réglages et continuent de guider les calculs.

**Ma position** mémorise le choix du mode automatique. Les coordonnées expirent après six heures. Au retour dans l’application, la position est actualisée si Android l’autorise. Choisir une ville ou oublier le lieu désactive ce mode.

Les écrans partagent le même contrôle avant planification et conservent le départ choisi par instant. Les graphiques proposent deux actions TalkBack pour passer d’une heure à l’autre. Dans le sélecteur de ville, **Oublier le lieu** supprime le lieu, les prévisions locales et le trajet en cours après confirmation. Le profil et l’avatar restent enregistrés.

La V2 améliore aussi la reprise de la carte, le chargement réseau et le rendu des Stories. Pour la V2, les 201 exécutions JVM et les 29 scénarios locaux du relais ont réussi. Pour la V13, les 205 exécutions JVM sont au vert. Lint Release signale six avertissements sans erreur. Voir la [recette V13](docs/recette-0.1.38.md).

### Site et confidentialité

Depuis la recherche de ville, **Confidentialité** ouvre la [politique de confidentialité](https://bike-weather.pages.dev/confidentialite/). Les réglages du trajet donnent aussi accès au [site Bike Weather](https://bike-weather.pages.dev/) et à la [demande de suppression](https://bike-weather.pages.dev/suppression/). Le navigateur ouvre la page française si Android utilise le français et la page anglaise sinon. L’envoi d’une demande reste manuel.

**Recette 0.1.37** — La V13 de test a été validée sur téléphone. Le fonctionnement du code 43 a été confirmé en test interne.

### Comparer les départs

Dans **Aujourd’hui**, faites défiler les heures pour actualiser la tenue, partager la sortie ou planifier un trajet. Les cartes Pluie, Vent et Air ouvrent chacune leur graphique. Touchez une barre ou faites glisser le doigt pour sélectionner une heure. Un trait relie la valeur à la barre choisie.

La version de test permet de suivre les appels depuis **Réglages → Mon trajet → Consommation des API**. Les totaux concernent uniquement ce téléphone.

- [Recette et maintenance · 0.1.30](docs/recette-0.1.30.md)
- [Suivi Excel · 0.1.30](docs/BikeWeather-0.1.30-UAT.xlsx)

### Quand rouler ?

Dans **Prochaines 24 h**, la hauteur des barres indique le score sur 100 pour la durée choisie. Dans **Semaine**, les quatre indicateurs correspondent au départ recommandé pour chaque jour. La feuille représente l’AQI et le vent est en km/h. Un tiret indique une valeur indisponible. Touchez la journée pour comparer ses heures, y compris si aucun départ favorable ne ressort.

**Planifier** sous le graphique reprend le lieu, le jour et l’heure du départ. Le formulaire permet de les modifier. Sur la fiche météo du trajet, **Modifier** conserve les étapes, **Nouveau** rétablit le lieu initial et efface la destination. **Partager** ouvre la préparation de la Story.

## Historique des versions précédentes

Les descriptions ci-dessous correspondent aux versions indiquées. Les anciennes vues Radar restent documentées pour la branche `radar-actif`.

- [Étude des API, essais Paris–Marseille et conditions de diffusion](docs/etude-api.md)
- [Recette et maintenance · 0.1.29](docs/recette-0.1.29.md)
- [Suivi Excel · 0.1.29](docs/BikeWeather-0.1.29-UAT.xlsx)

- [Règles et recette du sélecteur horaire · 0.1.28](docs/recette-0.1.28.md)
- [Suivi Excel · 0.1.28](docs/BikeWeather-0.1.28-UAT.xlsx)

### Choisir son départ · 0.1.28

Dans **Aujourd’hui**, chaque barre évalue la sortie entière pour un départ à cette heure. Le bandeau indique une plage météo ou un seul départ. Le fond vert pâle repère les départs compatibles retenus. **Choisir** déplace le sélecteur et actualise la tenue. Changer les paramètres recalcule la recommandation sans déplacer la sélection.

Les alertes rouges excluent les départs concernés. Le conseil repose sur les prévisions du lieu sélectionné et ne garantit pas la sécurité du parcours. **92 tests JVM réussis**, version validée sur téléphone.

- [Recette et maintenance de Ma Story · 0.1.27](docs/recette-0.1.27.md)
- [Suivi Excel · 0.1.27](docs/BikeWeather-0.1.27-UAT.xlsx)

### Ma Story · 0.1.27

Depuis **Aujourd’hui** ou **Trajet**, toucher **Partager ma sortie** sous la tenue. Choisir le message et le fond, puis toucher la miniature animée pour voir la Story verticale. Modifier le départ ne change que la Story. Enregistrer un avatar le conserve dans toute l’application.

La vidéo de 12 secondes est créée localement au premier partage ou enregistrement. Tant que Ma Story reste ouverte, le dernier MP4 disponible peut être réutilisé à contenu identique. Vérifier les lieux et visages visibles sur une photo avant de partager.

Le pédalage est accéléré de 10 %. Les rayons à contour sombre et intérieur clair partagent un même dessin sur tous les écrans et dans la vidéo. **85 tests JVM réussis**, rendu validé sur téléphone.

### Historique des versions précédentes

- [Guide des libellés, partage et recette 0.1.22](docs/recette-0.1.22.md)
- [Suivi et résultats de recette 0.1.22 (Excel)](docs/BikeWeather-0.1.22-UAT.xlsx)

### Modifier les libellés FR et EN

Les neuf fichiers XML existent en [anglais par défaut](src/main/res/values) et en [français](src/main/res/values-fr). Conserver les mêmes clés, paramètres et positions dans les listes. Pour changer le lien sous la cycliste uniquement dans **Aujourd’hui**, modifier `today_avatar_link` dans [strings_today.xml](src/main/res/values/strings_today.xml) dans chaque langue. Le [guide](docs/recette-0.1.22.md) explique les références partagées et les formats dynamiques.

**Contrôles 0.1.22** — 82 tests JVM réussis. L’APK contient les 393 chaînes et les 8 tableaux de la migration. Les tests d’interface ont été compilés. L’utilisateur a validé la version sur téléphone.

### Partager ma sortie · 0.1.21

Dans **Aujourd’hui** ou **Trajet**, toucher **Partager ma sortie** sous la tenue. Choisir un message et un fond, puis vérifier l’aperçu avant d’enregistrer ou de partager la vidéo. Aujourd’hui fonctionne sans itinéraire. Trajet ajoute la distance, le mini-vélo et les trois étapes.

### Référence précédente · 0.1.20

- [Guide et recette 0.1.20](docs/recette-0.1.20.md)
- [Suivi et résultats de recette 0.1.20 (Excel)](docs/BikeWeather-0.1.20-UAT.xlsx)

### Aujourd’hui et Trajet · 0.1.20

Dans **Aujourd’hui**, faites défiler les heures sur 24 h et touchez la cycliste pour modifier votre avatar. Les cartes Pluie, Vent et Air partagent la même présentation. Les éoliennes en mer identifient le vent.

Dans **Trajet**, ouvrez **Météo et tenue** pour comparer les trois étapes et retrouver **Créer une Story** sous la tenue. Les deux onglets affichent les vêtements principaux en images et conservent les conseils et les équipements à emporter.

**Contrôles 0.1.20** — 75 tests JVM réussis. APK ARM64 signé. Le rendu corrigé a été validé sur téléphone.

### Référence précédente · 0.1.19

- [Guide et recette sur téléphone](docs/recette-0.1.19.md)
- [Suivi et résultats de recette 0.1.19 (Excel)](docs/BikeWeather-0.1.19-UAT.xlsx)

### Stories et avatars · 0.1.14 à 0.1.19

Depuis Trajet, créez une vidéo verticale de 12 secondes sur un paysage météo animé ou une photo personnelle. Le mini-vélo indique la progression entre départ, mi-parcours et arrivée. Visionnez le MP4 avant de l’enregistrer ou de le partager via Android.

**Mon avatar** conserve vos choix sur le téléphone pour Aujourd’hui, Trajet et les Stories. La 0.1.19 corrige la superposition du carré sur la manche et la veste de pluie pour les deux avatars.

**Contrôles 0.1.19** — 75 tests JVM réussis. Version validée sur téléphone avec confirmation du rendu du carré.

## Historique

- [Suivi des user stories et recette 0.1.13 (Excel)](docs/BikeWeather-0.1.13-UAT.xlsx)
- [Guide de la 0.1.13 et essais sur téléphone](docs/recette-0.1.13.md) · [Guide technique de base 0.1.11](docs/technique-0.1.11.md) · [PDF 0.1.11](docs/technique-0.1.11.pdf)

### Nouveautés de la 0.1.13

Trajet et Semaine reprennent les icônes et les couleurs d’Aujourd’hui pour la pluie, le vent et l’AQI. Dans le détail de chaque journée, le libellé météo reprend le pictogramme du jour. Les quatre badges s’enchaînent selon la place disponible. Les prévisions et les calculs restent inchangés.

**Contrôles 0.1.13** — 66 tests JVM réussis et validation globale sur téléphone de la version corrigée.

### Nouveautés de la 0.1.12

- **Aujourd’hui** affiche pluie, vent, rafales et AQI sous la température. Les trois cartes illustrées ouvrent le radar ou les détails horaires. Choisir une heure depuis le vent ou l’air met à jour le départ. Les protections inutiles sont masquées. « Facultatif » est replié par défaut dans Aujourd’hui et ouvert dans Trajet.
- **Trajet** affiche les maxima de pluie, vent, rafales et AQI dans « Ma tenue à vélo ». Toucher chaque ligne pour consulter les étapes. Les coordonnées des trois points, arrondies au millième de degré, sont envoyées à Open-Meteo pour la météo et la qualité de l’air. Une panne de l’air laisse la tenue disponible.
- **Radar** vérifie les dernières observations au retour, affiche leur âge et propose de réessayer si nécessaire. Les sources partagent une légende qualitative. Sur une zone opaque, le suivi peut utiliser les contrastes de luminosité. Seul le calcul de mouvement utilise une moyenne locale.

### Trajet

1. **Choisir les lieux.** Rechercher deux adresses ou réutiliser le lieu approximatif d’Aujourd’hui. Vérifier les libellés, puis consulter la carte zoomable. Inverser les lieux relance le calcul vélo.
2. **Choisir le départ.** Les 24 créneaux partagent le même tracé. La vitesse moyenne détermine la durée et l’arrivée. La durée manuelle d’Aujourd’hui reste indépendante.
3. **Préparer la tenue.** Consulter les prévisions horaires au départ, à mi-distance du tracé et à l’arrivée. Les trois catégories de vêtements tiennent compte de ces points et du profil vélo. Des averses restent possibles entre les points.

**Historique des itinéraires.** La [procédure de la 0.1.11](docs/trajet-0.1.11.md) décrivait les clés personnelles. La [0.1.31](docs/recette-0.1.31.md) utilisait un code partagé. Sur develop, suivre la [procédure App Check](docs/recette-0.1.35.md).

**Essai de référence du 21 décembre 2026.** Hôtel de ville de Bezons → Grande Arche de la Défense, 5 522,9 m et 17 minutes à 20 km/h. La recherche « Mairie de Bezons » peut proposer le centre de la commune avant la mairie.

### Cycliste animée · 0.1.10

Dans Aujourd’hui, la cycliste pédale en continu. Le haut et le bas reprennent les recommandations « À porter ». Le ciel, les précipitations et le vent suivent le créneau choisi. Modifier le profil peut changer la tenue. Les détails de l’équipement restent dans la liste.

**Correctif validé sur téléphone** — lors d’un balayage entre deux heures, la cycliste continue de pédaler jusqu’à ce que le dessin suivant soit prêt. Le passage fugitif à l’illustration statique a disparu. Le numéro de version interne 15 identifie cette mise à jour de la première 0.1.10 (code 14).

- [Sélection des calques](src/main/java/fr/bikeweather/RideScene.kt) · [Chargement et rendu Lottie](src/main/java/fr/bikeweather/AnimatedRide.kt) · [Génération des 41 fichiers](tools/ride/README.md).
- [Test Android de transition](src/androidTest/java/fr/bikeweather/RideTransitionTest.kt) · [Test en direct à Marseille](src/liveTest/java/fr/bikeweather/LiveRideTest.kt).
- À compléter côté illustration, les accessoires détaillés, la neige et un décor nocturne dédié.

### Qualité de l’air et pluie

Dans Aujourd’hui, toucher Pluie pour rejoindre les détails sous la tenue. Toucher AQI pour comparer les heures et sélectionner un départ sur le graphique. Dans Semaine, ouvrir un jour pour lire l’heure du pic.

[AirQuality.kt](src/main/java/fr/bikeweather/AirQuality.kt) lit l’[API Air Quality d’Open-Meteo](https://open-meteo.com/en/docs/air-quality-api) pour les coordonnées du lieu. CAMS ENSEMBLE et CAMS Global fournissent des prévisions régionales. Les conditions peuvent varier au niveau de la rue. Usage personnel de l’API gratuite uniquement.

- Le départ utilise l’indice européen à l’instant Unix choisi. La pluie couvre l’heure suivante. L’indice ne modifie pas les règles vestimentaires.
- [AirUi.kt](src/main/java/fr/bikeweather/AirUi.kt) distingue six niveaux de qualité, avec les bornes supérieures incluses de 20, 40, 60, 80 et 100 puis les valeurs au-delà de 100. Le polluant dominant est celui dont le sous-indice égale l’indice global, ex æquo inclus. Les concentrations des cinq polluants sont en µg/m³.
- Semaine affiche le premier maximum de chaque jour civil local sur quatre jours au plus. Un astérisque signale un jour partiel. Un tiret indique une valeur absente.
- [WeatherModel.kt](src/main/java/fr/bikeweather/WeatherModel.kt) relit le cache indépendant de l’air à chaque chargement météo. Rafraîchissement après une heure ou sur demande, secours pendant six heures, remise à zéro au changement de lieu. Le téléphone contacte directement `air-quality-api.open-meteo.com`.
- Test réel ciblé avec `./gradlew -PliveApis testDebugUnitTest --tests fr.bikeweather.LiveApiTest.airBezons`. Autoriser aussi `api.open-meteo.com` pour la correspondance avec les 24 départs météo.

- [Règles vestimentaires](docs/tenues-0.1.7.md) · [Simulateur de tenue](docs/tenues-0.1.7.html). Les règles de la 0.1.7 restent en vigueur. Télécharger les fichiers HTML pour les consulter hors ligne.

**Rappel des changements de la 0.1.8** — ajout de Semaine, remplacement de la vue radar 2 h par 1 h, nouvelle vue 30 min par défaut et pas horaires fixes sur la carte 24 h. Les trois vues démarrent à « Maintenant » et bouclent depuis le cran précédent. L’accueil conserve ses 24 h. L’extension à 60 h est abandonnée.

**Contrôles 0.1.12** — 66 tests JVM réussis. Android Lint sans anomalie. Tests instrumentés compilés, sans exécution sur émulateur. Vérifications réseau sur 24 départs entre Bezons et La Défense avec météo et AQI, et sur 13 images RainViewer. Validation globale sur téléphone.

### Installation et essai

Sur le téléphone ARM64 de test, extraire le ZIP puis ouvrir l’APK signé pour installer Bike Weather Test ou mettre à jour la 0.1.34 de même signature. Android 8 minimum. Open-Meteo reçoit la recherche de ville et les coordonnées météo. Cloudflare et HeiGIT reçoivent les recherches d’adresses de Trajet et les deux extrémités du parcours. Le cache météo privé est actualisé après 30 min au premier plan et peut être consulté avec avertissement pendant 6 h en cas de panne.

- **Aujourd’hui** — balayer les heures ou toucher un créneau. Le cadre noir accompagne les premières et dernières heures et reste fixe au centre entre les deux. Les heures défilent dessous et se calent au relâchement. La tenue suit l’heure sélectionnée. Vérifier la première et la dernière heure ainsi que le retour de la carte.
- **Trajet** — vérifier la distance et l’arrivée, comparer deux heures et changer la vitesse. Tester le retour de la tenue à la carte, puis effacer le trajet.
- **Semaine** — comparer aujourd’hui et les six jours suivants dans le fuseau du lieu. Toucher une ligne pour le temps prévu, le cumul de précipitations (mm) et la rafale maximale (km/h). Vérifier que le départ sélectionné reste le même au retour.
- **Radar** — la vue 30 min s’ouvre par défaut. Chaque vue commence à « Maintenant », indépendamment du départ sélectionné dans Aujourd’hui. Le premier cran montre le pas précédent.

| Vue | Unique cran passé | Dernier cran | Pas fixe | Positions |
|---|---|---|---|---|
| 30 min | −5 min | +30 min | 5 min | 8 |
| 1 h | −10 min | +1 h | 10 min | 8 |
| 24 h | −1 h | +24 h | 1 h | 26 |

**Lecture** — les trois vues démarrent sur « Maintenant » à l’ouverture. Après la dernière image, la lecture reprend au tout début de la barre (−5 min, −10 min ou −1 h selon la vue) puis repasse par « Maintenant ». Le curseur suspend la lecture. Le bouton « Maintenant » permet de revenir à l’heure actuelle. L’heure de l’image, sa position relative et le compteur sont sous la barre. Délais de 950 ms par image et 1,8 s en fin de boucle. Une pause choisie manuellement est conservée au retour du premier plan.

**Sources** — [Nowcast.kt (archive)](https://github.com/wk-chocoboy/weather-bike/blob/bfd86ad0be5d8914e00934c28ee76daf13cc6b71/src/main/java/fr/bikeweather/Nowcast.kt) réserve la mention « Observé » aux images RainViewer correspondant exactement à l’heure du cran. Pour les deux vues courtes, le téléphone peut déplacer l’extrait local de 192 × 192 pixels au zoom 7 selon le mouvement mesuré sur deux observations voisines espacées de dix minutes. L’extrapolation est limitée à 20 minutes depuis l’observation, retard de publication compris. Si la mesure est incertaine, elle est ignorée.

**Estimations** — pour les autres positions des vues courtes, l’intensité en mm/h est estimée entre les milieux des quarts d’heure voisins. Les pas de 5 et 10 min concernent l’affichage. La vue 24 h indique l’heure du repère et la tranche horaire du modèle qui le contient. À 14 h 37, le cran +24 h représente le cumul de demain entre 14 h et 15 h. La grille régionale complète les heures manquantes du modèle HD, y compris le créneau passé. Les données manquantes ne doivent pas être interprétées comme une absence de pluie.

**Zoom** — pincer ou utiliser + et − pendant la lecture. « Recentrer » revient au départ et au zoom initial. La prévision HD reste centrée sur le départ. La carte régionale s’élargit par paliers, sans changer le cumul au repère. Un chargement peut être différé pour respecter le quota.

### Données de la semaine

[Weather.kt](src/main/java/fr/bikeweather/Weather.kt) demande à Open-Meteo sept journées civiles dans la requête météo existante. Les champs `daily` couvrent toute la journée, y compris les heures déjà passées aujourd’hui. Le code météo résume le phénomène le plus marqué. La goutte indique la plus forte probabilité horaire de précipitations, distincte du cumul journalier. Le vent est le maximum horaire à 10 m. Les rafales sont séparées.

[Week.kt](src/main/java/fr/bikeweather/Week.kt) place les minima et maxima arrondis sur une échelle commune en °C. Un tiret indique une valeur inconnue. Après minuit, les journées passées du cache disparaissent. Une série courte est signalée. [WeekTest.kt](src/test/java/fr/bikeweather/WeekTest.kt) couvre aussi les changements d’heure et la compatibilité avec le cache horaire de la 0.1.7.

### Carte prévisionnelle

[AROME France HD via Open-Meteo](https://open-meteo.com/en/docs/meteofrance-api) fournit 425 points (25 × 17 à 0,01°, environ 18 km de côté à Bezons). Les modèles meteofrance_arome_france_hd et meteofrance_arome_france_hd_15min sont interrogés ensemble. Les horaires indiquent la fin des cumuls. La fenêtre locale utilise une interpolation bilinéaire et un raccord progressif à la carte régionale. La grille HD est conservée 3 h au maximum en mémoire et relue depuis le cache privé au redémarrage si elle reste valide.

Chaque échelle régionale utilise 81 points espacés de 4, 12, 36 ou 108 km. La carte utilise AROME Seamless dans le domaine du modèle et la sélection automatique ailleurs. Le gris indique les nuages, la palette commune l’intensité qualitative de la pluie et le brun une pluie inconnue.

En usage personnel, 425 unités par grille sur [600/min](https://open-meteo.com/en/pricing). Pour le commercial, étudier les [fichiers spatiaux CC BY 4.0](https://github.com/open-meteo/open-data) partagés par zone, vérifier le flux et mesurer le coût de décodage. La licence des fichiers ne couvre pas l’API hébergée. RainViewer historique nécessite un accord commercial.

### Compiler et contrôler

JDK 21, SDK Android 36, Build Tools 35.0.0, Gradle Wrapper 8.11.1. Dans le cloud actuel, exécuter `source /workspace/android-build/env` depuis Bash. Ailleurs, définir JAVA_HOME et ANDROID_HOME. Restaurer les fichiers Firebase hors Git selon le [guide](backend/dev/README.md). Depuis la racine du dépôt, exécuter

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug assembleDebugAndroidTest
```

Pour Bike Weather Test ARM64, utiliser `./gradlew -Parm64Only assembleDebug`. Récupérer l’APK sous `build/outputs/apk/debug/`. Avec Android Platform-Tools et un appareil de test, lancer `./gradlew connectedDebugAndroidTest`. La signature de débogage est réservée aux essais. Les notices MapLibre Native Android 11.13.5 sont intégrées dans [les ressources](src/main/assets/MapLibre-NOTICES.md).

## Archives et cadrage initial

Les sections suivantes retracent les choix de conception. Pour le comportement actuel, consulter le [complément 0.1.12](docs/recette-0.1.12.md) et le [guide 0.1.11](docs/technique-0.1.11.md). Versions précédentes du guide [0.1.10](docs/technique-0.1.10.md), [0.1.9](docs/technique-0.1.9.md), [0.1.8](docs/technique-0.1.8.md), [0.1.7](docs/technique-0.1.7.md) et [0.1.6](docs/guide-0.1.6.md).

### Ancienne [maquette interactive](maquette.html) · référence graphique

Ouvrir le fichier HTML autonome dans un navigateur. À Bezons, comparer 8 h et 18 h, consulter le radar puis revenir et changer la vitesse ou l’effort en haut à droite. Les données, les seuils et la carte sont fictifs. Aucun appel réseau. La sélection de ville reste à développer.

**Direction validée** — interface minimaliste claire et carte animée. La vidéo de référence montre un fond stable, des précipitations qui évoluent et une barre de lecture. La maquette propose une boucle de 13 images simulées sur deux heures, de 05 h 55 à 07 h 55. Ce pas de dix minutes illustre l’interaction. En production, utiliser les dates et intervalles effectivement disponibles, ne lire que les observations reçues et signaler les lacunes. Ne pas extrapoler une prévision. Suspendre la lecture hors écran.

**Vérifié dans Chromium** — sélection des 24 créneaux, imperméable à 18 h, conservation du départ en revenant du radar, modification des réglages et largeur de page à 320, 360 et 412 px. Le test du radar couvre les 13 images en ordre, le retour en boucle, la pause, les trois vitesses, le curseur, la dernière image, le zoom, le déplacement, le recentrage et l’arrêt en changeant d’onglet. Les essais ne couvrent ni l’APK ni les fournisseurs réels.

## La décision à faciliter

Avant de partir au travail, de rentrer ou de sortir à vélo, savoir **quoi porter maintenant et quoi emporter**. La météo explique les choix. La carte permet de situer la pluie autour de la ville. Première cible proposée — trajets quotidiens en France métropolitaine, vélo classique ou électrique, français, unités métriques, usage personnel sans publicité.

Le cahier des charges impose trois piliers, la confidentialité et des règles locales explicables. Le schéma fourni s’y prête. Il manque le fournisseur du fond de carte, distinct des images radar. La version claire donne la priorité aux informations de départ et à la tenue avec une illustration originale de cycliste, des pictogrammes légendés et des séparateurs fins. Une flèche de direction du vent doit préciser sa provenance.

## Complément de cadrage · archives XD et UAT

**Historique lu le 20/12/2026.** Les trois plans XD de 375 × 812 reprennent les données de l’accueil. Analyse des calques et de l’aperçu intégré, sans parcours interactif défini. L’aperçu présente un vélo illustré, un verdict, les trois températures, le vent, la pluie, l’air et trois onglets (aujourd’hui, heures, jours). Les captures concurrentes restent absentes. Le cahier des charges actuel ajoute explicitement la tenue et la carte, absentes des 17 descriptions météo du classeur.

| Feuil1 · lignes | Demandes historiques | Décision ou piste |
|---|---|---|
| 2–7 | Aujourd’hui, air, vent, température, deux ressentis, pluie | Garder les informations météo, reporter l’air et qualifier le confort cycliste. |
| 8–12 | Température, deux ressentis, pluie et air sur 60 h | Maintenir les 24 h et abandonner les 60 h. |
| 13–18 | Vent, température, deux ressentis et pluie sur 10 jours, air sur 4 jours | Afficher vent, température et précipitations sur 7 jours. Ressentis journaliers et air hors version. |
| 19–22 | Deux codes sans description, gestion de dossiers hors connexion et changement de langue | Écarter la gestion de dossiers étrangère au produit. Conserver un état hors ligne météo et le français initial. |

Sur 19 descriptions, 8 portent « No » et 11 ont un statut vide. Aucune validation positive consignée. Le code US-case-06 est réutilisé pour la pluie du jour et la pollution journalière. Les lignes servent donc de repères. Les documents originaux restent hors dépôt.

**Pistes techniques historiques.** Le lien Météo-France désigne AROME-PI (prévision immédiate), insuffisant pour prouver l’accès à des observations radar. MET Norway compact et complete sont deux formats de Locationforecast 2.0. Les références aux icônes sont répétées. Garder les alternatives MET et Nominatim du comparatif, différer WAQI et ne pas mélanger ses indices avec l’échelle européenne. Accès historiques non utilisés, disponibilité des anciennes URL non testée.

**Calculs à ne pas recopier.** En A49, la conversion en Fahrenheit est calculée puis ignorée dans la régression de chaleur. Les parenthèses de la correction par faible humidité diffèrent aussi de la formule commentée. La table Wind Chill jointe concerne la peau du visage exposée et les engelures. Elle ne modélise ni l’effort ni l’isolation des vêtements.

**Critères proposés pour les futurs tests** — éviter un verdict global favorable si un indicateur signale un danger, expliquer chaque conseil par des conditions observables et ne déduire aucun seuil de danger du seul exemple de vent à 23 km/h. Un changement d’heure doit actualiser ensemble pluie, vent, confort et tenue. Si l’information manque, signaler l’incertitude. Ces critères restent à valider et à tester.

## MVP validé et détails proposés

- **Aujourd’hui** — ville et actualisation, « Maintenant » ou départ choisi sur 24 h glissantes, tenue illustrée, protection à emporter et raison courte. Température de l’air, ressenti météo, confort à vélo, pluie en % et mm avec intervalle. Vent, rafales, humidité et détails accessibles en dépliant. Changer d’heure recalcule tout localement et distingue clairement le futur du présent.
- **Radar** — prévisions par défaut, historique distinct, zoom, déplacement, recentrage, animation, curseur, progression et pas de temps.
- **Localisation** — recherche de ville sur validation, désambiguïsation, dernier lieu mémorisé. Position approximative sur demande au premier plan uniquement. Si refus, recherche toujours accessible. Aucun géocodage inverse indispensable.
- **Ensuite** — Reporter l’air (indice européen CAMS, date et source visibles, maille régionale). Écarter du MVP comptes, publicité, suivi de trajet, serveur, IA à l’usage, avatars et profil physiologique.

## Sources et arbitrages

Consultation le **20/12/2026** des sources officielles publiées sur GitHub, liées ci-dessous. L’état déployé peut différer. Complexité indiquée pour Android. Les licences du logiciel, des données et du service hébergé sont distinctes.

| Choix proposé | Apport et limites | Accès, droits et coût |
|---|---|---|
| [Open-Meteo Forecast](https://github.com/open-meteo/open-meteo-website/blob/7083b2000008b0c1130b7db0281297e3a5f48e7f/src/routes/en/docs/+page.svelte) et [recherche](https://github.com/open-meteo/open-meteo-website/blob/7083b2000008b0c1130b7db0281297e3a5f48e7f/src/routes/en/docs/geocoding-api/+page.svelte) · faible | Un fournisseur, JSON, monde, /v1/forecast et /v1/search. Température, ressenti, humidité, vent et direction, rafales, code temps, cumul et probabilité. GeoNames pour la ville et le fuseau. | [Conditions](https://github.com/open-meteo/open-meteo-website/blob/7083b2000008b0c1130b7db0281297e3a5f48e7f/src/routes/en/terms/+page.svelte), [licence](https://github.com/open-meteo/open-meteo-website/blob/7083b2000008b0c1130b7db0281297e3a5f48e7f/src/routes/en/licence/+page.svelte), [offres](https://github.com/open-meteo/open-meteo-website/blob/7083b2000008b0c1130b7db0281297e3a5f48e7f/src/routes/en/pricing/+page.svelte). Sans clé en non-commercial, moins de 600 appels/min, 5 000/h, 10 000/j, plafond de 300 000/mois. Données CC BY 4.0, créditer Open-Meteo et les sources dont GeoNames, lier la licence et signaler les transformations. Commercial ou dépassement → offre payante avec clé. |
| [RainViewer](https://github.com/rainviewer/rainviewer-api-example/blob/947b905421212735aa8661e063aa01f4a1dd02e3/README.md) · moyenne à forte | [Exemple](https://github.com/rainviewer/rainviewer-api-example/blob/947b905421212735aa8661e063aa01f4a1dd02e3/rainviewer-maplibre-example.html) avec manifeste public, radar.past, horodatage, animation. **Personnel**, PNG 512 px, palette Universal Blue, zoom natif 7. Ni satellite ni prévision dans cette offre. | [API](https://www.rainviewer.com/api.html) gratuite pour usage personnel sans clé. Crédit visible avec lien, cache recommandé, sans garantie de disponibilité. Contacter RainViewer avant commercialisation. |
| [Tuiles OSM](https://github.com/openstreetmap/owg-website/blob/2fe2a37f5af8302d8e97871e76cb1c67a7b1db75/policies/tiles.md) et [MapLibre Native Android](https://github.com/maplibre/maplibre-native/blob/3541dcac6e031d277d4e0deda83be46946873d4c/platform/android/LICENSE.md) · moyenne | Fond raster et superposition radar. MapLibre sous BSD-2-Clause, conserver les notices. Vérifier le client HTTP et le cache avant adoption. | Données OSM sous ODbL, afficher © OpenStreetMap contributors avec lien. Serveur communautaire sans garantie ni quota réservé, blocage possible y compris en commercial. Agent HTTP propre à l’appli, cache selon en-têtes ou au moins 7 jours à défaut. Aucune prélecture ni carte hors ligne téléchargée. |
| [MET Norway](https://github.com/metno/weatherapi-docs/blob/23d20d99698e388254d9db0cd93467c0aec99e01/doc/locationforecast/HowTO.md) · alternative météo, moyenne | Locationforecast 2.0, [monde à ~9 km, 4 mises à jour/j](https://github.com/metno/weatherapi-docs/blob/23d20d99698e388254d9db0cd93467c0aec99e01/doc/locationforecast/datamodel.md). Vérifier les champs régionaux, notamment rafales et probabilités. Moins direct pour le ressenti et la ville. | [CC BY 4.0 / NLOD](https://github.com/metno/weatherapi-docs/blob/23d20d99698e388254d9db0cd93467c0aec99e01/doc/License.md), commercial possible, sans clé, [identification, cache et accord au-delà de 20 req/s par application](https://github.com/metno/weatherapi-docs/blob/23d20d99698e388254d9db0cd93467c0aec99e01/doc/TermsOfService.md). Proxy exigé à fort trafic. |
| [Nominatim public](https://github.com/openstreetmap/owg-website/blob/2fe2a37f5af8302d8e97871e76cb1c67a7b1db75/policies/nominatim.md) · écarté | Géocodage redondant, autocomplétion interdite. | OSM, attribution, maximum 1 requête/s pour toute l’application. Pas de capacité commerciale garantie. |
| [Météo-France via Open-Meteo](https://github.com/open-meteo/open-meteo-website/blob/7083b2000008b0c1130b7db0281297e3a5f48e7f/src/routes/en/docs/meteofrance-api/+page.svelte) et [air](https://github.com/open-meteo/open-meteo-website/blob/7083b2000008b0c1130b7db0281297e3a5f48e7f/src/routes/en/docs/air-quality-api/+page.svelte) | AROME HD jusqu’à ~1,5 km, nouvelles simulations toutes les 3 h, variables limitées. Préférer la sélection automatique. CAMS Europe ~11 km, prévision actualisée toutes les 24 h, pas une mesure de rue. | Même service hébergé, respecter aussi les crédits de chaque source. Aucun appel air au MVP. |

**Radar** — la [palette officielle](https://www.rainviewer.com/api/color-schemes.html) distingue pluie et neige. Le [zoom radar natif maximal](https://www.rainviewer.com/api/weather-maps-api.html) de 7 correspond à environ 400 m par pixel à Bezons sur une tuile de 512 px. Agrandir n’augmente pas la résolution. Un pixel transparent peut aussi signaler une absence de couverture.

## Confort et vêtements · cadrage initial

Les règles actuelles sont décrites dans [la fiche 0.1.7](docs/tenues-0.1.7.md).

1. Afficher séparément l’air et le ressenti fourni par la météo (vent, humidité, rayonnement déjà combinés). Les conditions actuelles sont modélisées au pas de 15 min, parfois interpolées. Ne pas leur ajouter un second refroidissement.
2. Pour le vélo, proposer **un niveau de confort et une plage de vent apparent**. Vitesse par défaut validée de 20 km/h, modifiable. Si cap connu, pour une direction météo de provenance et un cap mesurés depuis le nord, écart θ, vitesse vélo v et vent w en km/h, utiliser √(v² + w² + 2vw cos θ). Sans cap, afficher les extrêmes |v−w| à v+w, sans leur attribuer de probabilité. À 20 et 17 km/h, cela donne 3 à 37 km/h, 26 de travers. Le vent à 10 m est une approximation, les rues et abris changent l’exposition.
3. [MetPy](https://github.com/Unidata/MetPy/blob/db468230546b0f2b382d23ef13a5088fc498398c/src/metpy/calc/basic.py) limite le refroidissement éolien à ≤10 °C et vent >3 mph (~4,8 km/h), et masque l’indice de chaleur sous 80 °F (~26,7 °C). Ces indices ne décrivent pas l’effort cycliste. [UTCI](https://github.com/CenterForTheBuiltEnvironment/pythermalcomfort/blob/86f990626cf051fdabdc149f481f4255cf0039c4/pythermalcomfort/models/utci.py) nécessite notamment une température radiante. Le [modèle de Gagge](https://github.com/CenterForTheBuiltEnvironment/pythermalcomfort/blob/86f990626cf051fdabdc149f481f4255cf0039c4/pythermalcomfort/models/two_nodes_gagge.py) traite isolation, métabolisme, convection et évaporation. Trop d’entrées inconnues pour annoncer des degrés précis. [Bibliographie scientifique](https://github.com/CenterForTheBuiltEnvironment/pythermalcomfort/blob/86f990626cf051fdabdc149f481f4255cf0039c4/docs/documentation/references.rst) consultée via la bibliothèque, sans lecture des études originales. Aucune validation spécifique cycliste établie ici.
4. Règles Kotlin centralisées. Partir de la température de l’air, puis ajuster protection au vent, pluie et ventilation par effort. Exemple de seuils **à expérimenter**, sans valeur médicale — sous 10 °C, jambes couvertes et gants longs, de 10 à 18 °C couche légère amovible, au-dessus tenue respirante. Près d’un seuil proposer une option plutôt que changer toute la tenue. Effort modéré par défaut, léger (dont VAE assisté) ou intense, sans correction arbitraire en degrés. Vent soutenu au frais → coupe-vent, pluie en cours → imperméable respirant qui le remplace, risque ultérieur → protection à emporter. Chaleur humide → favoriser l’aération. Si les scénarios vent de face et arrière divergent, indiquer l’option à emporter. Calibrer sur trajets réels.
5. Pour un départ à 8 h, la probabilité et le cumul horaires marqués 9 h décrivent l’heure **précédente**. Ne pas confondre risque, intensité et pluie actuelle. Utiliser des instants UTC et afficher le fuseau du lieu. Ne jamais convertir une valeur manquante en zéro.

## Architecture, coût et vérification

[Android natif Kotlin et Compose](https://github.com/android/compose-samples/blob/924e1b5587f54f1a8b48c39aee0f30c2f503f97d/README.md), un module. Interface et ViewModel → accès HTTPS et dernier résultat valide par lieu, fonctions pures pour les règles. Préférences locales minimales. Aucune clé confidentielle dans l’APK. Les fournisseurs voient l’IP et selon l’appel la zone, la recherche ou les tuiles. Minimiser la précision transmise. Pas de collecte en arrière-plan. Horodater validité et téléchargement, signaler le cache périmé, masquer les conseils hors période, traiter refus, quota, erreur réseau et radar indisponible séparément.

**Estimation initiale hors grille prévisionnelle.** Deux ouvertures espacées par jour, cache météo 30 min, un appel groupé par ouverture, une recherche tous les dix jours. Hypothèse prudente de 2 unités par appel météo (pondération au-delà de 10 variables, à mesurer). Une ouverture radar par jour, un manifeste, 6 tuiles radar et 12 de fond visibles sans déplacement, avant cache. Mois de 30 jours.

| Actifs/j | Requêtes météo + ville/j | Unités estimées/mois | Manifestes/j | Tuiles radar/j | Fond/j |
|---:|---:|---:|---:|---:|---:|
| 1 | 2,1 | 123 | 1 | 6 | 12 |
| 100 | 210 | 12 300 | 100 | 600 | 1 200 |
| 1 000 | 2 100 | 123 000 | 1 000 | 6 000 | 12 000 |
| 10 000 | 21 000 | 1 230 000 | 10 000 | 60 000 | 120 000 |

**Quota de la carte prévisionnelle** — en plus des 425 unités HD, compter 81 unités par échelle régionale et quart d’heure consultés. Une ouverture par jour avec une seule échelle représente environ 15 180 unités par mois. Le limiteur local réserve une marge pour le premier onglet et diffère les changements d’échelle au-delà de 590 points sur 61 secondes. Le compteur est en mémoire et ne couvre pas les redémarrages ni les autres applications.

À usage personnel, objectif de 0 $ récurrent sous réserve du radar. À 100 et 1 000, météo à 0 $ si non commerciale et sous tous les plafonds, pics inclus. Dès diffusion, radar et capacité du fond à renégocier ou revérifier. À 10 000, l’hypothèse dépasse même le forfait météo 1 M, étudier 5 M. Montants Stripe non vérifiés. Six images multiplient par six les tuiles radar. À titre d’hypothèse, 50 ko par PNG radar et 30 ko par tuile de fond donnent 660 ko par vue fixe et 2,16 Mo pour six images hors manifeste. Mesurer avant d’activer l’animation.

**Contrôles 0.1.5** — 22 tests JVM réussis, Android Lint sans alerte. Prévisions réelles de Bezons testées sur la JVM aux quatre échelles pour les trois pas. 18 images de 15 min puis 20 images horaires lors de cet essai. Les deux tests instrumentés sont compilés. Pas d’émulateur ni de téléphone dans ce cloud pour les exécuter. Vérifier le zoom, le passage à l’heure et le cumul au repère sur appareil.

**Accès du cloud confirmé le 20 décembre 2026 à 20 h 48 UTC.** Cinq tests en direct réussis depuis la JVM. Recherche de Bezons, Marseille et Montréal, fuseaux locaux, valeurs actuelles, unités, décalage des cumuls et probabilités de pluie et 24 conseils par ville. Une tuile OpenStreetMap et 13 images RainViewer distinctes de 512 px reçues pour Bezons, de 19 h 40 à 21 h 40 heure de Paris. Dernière image vieille de huit minutes lors de l’essai. Raccord entre les deux tuiles radar adjacentes vérifié séparément sur fond OSM hors Android. Aucun résultat de ces tests ne garantit le rendu MapLibre sur téléphone.

**Essai complémentaire à 22 h 20 UTC** — 81 points réels autour de Bezons. Les 96 quarts d’heure ont été lus et les 24 cumuls horaires au repère vérifiés. Avec le rendu 0.1.3, les mêmes données produisent 61 images transparentes et 35 images avec pluie, contrôlées hors Android.

Pour tester uniquement la nouvelle carte, lancer `./gradlew -PliveApis testDebugUnitTest --tests '*LiveApiTest.aromeMap'`. Prévoir 506 unités. Espacer d’au moins une minute les essais multipoints. Les tests contactent les fournisseurs et écrivent les PNG sous `build/tmp/liveTiles`. Sans cette option, les tests unitaires restent indépendants des services externes.

- Météo et recherche — `api.open-meteo.com`, `geocoding-api.open-meteo.com`
- Radar et documentation — `api.rainviewer.com`, `tilecache.rainviewer.com`, `www.rainviewer.com`
- Fond de carte — `tile.openstreetmap.org`

**Suite** — tester sur appareil les permissions, le mode avion, le retour depuis l’arrière-plan, la fluidité de lecture et les pertes de réseau. Confirmer les conditions des fournisseurs avant toute commercialisation. Budget indicatif OpenAI de 60 $ sur 250 $ mensuels globaux, consommation inaccessible.
