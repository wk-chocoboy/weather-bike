# Bike Weather · Guide des données et des calculs

## D’où vient ma tenue ?

**Bike Weather pour Android · version 0.1.6 · code 7.** Ce guide décrit la version testée sur téléphone. Il distingue les valeurs reçues, les calculs faits sur l’appareil et les seuils choisis pour le prototype.

> **Le point clé** — La tenue dépend de la météo au point de départ pour le créneau choisi. Déplacer le curseur du radar ne la recalcule pas. Changer d’heure dans « Aujourd’hui », de vitesse ou d’effort la recalcule.

### Du lieu choisi au conseil

| Étape | Source | Ce que fait Bike Weather |
|---|---|---|
| 1 · Lieu | GeoNames via Open-Meteo ou Android | Retient les coordonnées du départ. Le trajet complet et son orientation sont inconnus. |
| 2 · Météo | Prévision automatique Open-Meteo | Associe les conditions à l’heure choisie, puis récupère le risque, le cumul et les rafales du créneau. |
| 3 · Vélo | Vitesse et effort déclarés | Calcule une plage de vent apparent et classe le confort. |
| 4 · Tenue | Règles Kotlin locales | Choisit le haut, le bas, les gants et les messages de prudence. |
| 5 · Carte | RainViewer et modèles via Open-Meteo | Affiche séparément observations, extrapolations locales et prévisions, sur fond OpenStreetMap. |

### Exemple suivi dans le guide

À **8 °C**, avec un vent de **17 km/h**, un risque de pluie de **10 %**, un ciel dégagé et aucun cumul, tu roules à **20 km/h** avec un effort **modéré**.

- Le vent apparent va de **3 à 37 km/h** suivant le cap.
- L’application affiche **« Frais à froid »** et conseille un coupe-vent, un pantalon long et des gants longs.
- À effort léger, elle passe à **« Froid »**, avec gants chauds, sous-couche thermique et protection des oreilles.

### Où trouver la réponse ?

Météo et unités p. 2 · Ressenti et vent p. 3 · Vêtements p. 4 · Exemples et alertes p. 5 · Radar 2 h p. 6 · Prévisions et couleurs p. 7 · API, cache et sources p. 8.

## Ce que signifie chaque valeur

La fiche « Aujourd’hui » utilise la sélection automatique de modèles d’Open-Meteo. Le modèle exact peut varier selon le lieu et l’échéance. Cela peut expliquer un écart avec la carte AROME. Les conditions actuelles sont modélisées, généralement au pas de 15 minutes. Elles ne constituent pas une mesure prise sur ton vélo.

### Pour un départ à 8 h

| Information | Champ Open-Meteo | Unité et instant utilisé |
|---|---|---|
| Air à 2 m | `temperature_2m` | °C à 8 h. Valeur décimale pour les seuils. |
| Ressenti météo | `apparent_temperature` | °C à 8 h, affichés séparément. |
| Humidité à 2 m | `relative_humidity_2m` | 0 à 100 % à 8 h. |
| Vent à 10 m | `wind_speed_10m` | km/h à 8 h. |
| Provenance du vent | `wind_direction_10m` | 0 à 360° à 8 h. Nord à 0°, est à 90°. |
| Jour ou nuit | `is_day` | 1 ou 0 à 8 h, pour l’icône. |
| Rafale maximale | `wind_gusts_10m` | km/h entre 8 et 9 h. |
| Risque de précipitations | `precipitation_probability` | 0 à 100 %, probabilité de dépasser 0,1 mm entre 8 et 9 h selon la documentation du fournisseur. |
| Cumul | `precipitation` | mm entre 8 et 9 h, neige comprise en équivalent eau. 1 mm équivaut à 1 litre par m². |
| État du ciel | `weather_code` | Code météo WMO de fin de créneau, sauf code actuel récent. |

### Pourquoi l’application lit aussi la ligne de 9 h

Pour le créneau de 8 h à 9 h, la probabilité, le cumul et les rafales sont lus à **9 h**, car ces valeurs décrivent l’heure écoulée. À 8 h 40, « Maintenant » conserve le créneau entier 8–9 h. Le risque ne porte donc pas uniquement sur les 20 minutes restantes.

Pour la première case, les valeurs « actuelles » disponibles remplacent celles de début d’heure si elles ont entre 0 et 30 minutes à la lecture. Le code actuel est prioritaire. Un cumul actuel strictement positif déclenche aussi une protection. La probabilité, le cumul horaire et les rafales restent ceux du créneau entier. Un risque de 60 % ne précise ni la durée ni la quantité de pluie.

> **Affichage** — Températures arrondies au degré. Vent, direction, humidité, probabilité et rafales convertis en entiers par troncature. La direction est ensuite arrondie au secteur le plus proche parmi 16, espacés de 22,5°. Les heures sont celles du lieu, à partir de secondes UTC.

## Ressenti météo, vent et confort

### 1 · Le ressenti en degrés vient d’Open-Meteo

La valeur reçue combine notamment température, humidité, vent et rayonnement. Bike Weather l’arrondit pour l’écran. La vitesse du vélo ne modifie pas cette valeur.

Dans le [code public du fournisseur](https://github.com/open-meteo/open-meteo/blob/564ec0ceede6563d4faa8bae96673f9267e04c6f/Sources/App/Helper/Meteorology.swift#L190-L199), une formule de référence utilise la température T en °C, l’humidité H en %, le vent à 10 m en **m/s** et le rayonnement R en W/m². Pour passer de km/h à m/s, diviser par 3,6.

- Vent estimé à 2 m, u = 0,75 × vent à 10 m.
- Pression de vapeur, e = (H / 100) × 6,105 × exp(17,27 × T / (237,7 + T)).
- Apport radiatif, Q = max(0, 0,1 × (R − 550)). Sans R, Q vaut 0.
- Ressenti = T + 0,348 × e − 0,70 × u + 0,70 × Q / (u + 10) − 4,25.

Cette formule documente le fournisseur. La version déployée du service peut évoluer. L’application utilise directement le champ reçu.

### 2 · Le téléphone calcule une plage de vent apparent

Avec v la vitesse vélo, w le vent météo en km/h et θ l’écart entre le cap et la provenance du vent, la vitesse relative vaut **√(v² + w² + 2vw cos θ)**.

Exemple avec un vélo à **20 km/h** et un vent de **17 km/h**.

| Sens du vent | Calcul | Résultat |
|---|---|---|
| De dos | Valeur absolue de 20 − 17 | 3 km/h |
| De travers | √(20² + 17²) | ≈ 26 km/h |
| De face | 20 + 17 | 37 km/h |

Sans cap connu, l’écran affiche les deux extrêmes. Les abris et les rues ne sont pas modélisés. Le choix du coupe-vent utilise v et w séparément, sans comparer leur somme à un seuil.

### 3 · Le confort à vélo est une catégorie

Dans l’ordre, **très froid** à 0 °C ou moins, puis **froid** si le critère froid de la page 4 est rempli, puis **frais à froid** sous 10 °C. Ensuite **frais** de 10 à moins de 15 °C et **doux** de 15 à moins de 25 °C. À partir de 25 °C, **chaud**, avec la mention **chaud et humide** dès 27 °C si l’humidité atteint 65 %.

> Aucun second ressenti en °C n’est calculé. Les catégories sont des règles expérimentales. L’humidité change le libellé de chaleur, sans modifier directement les vêtements.

## Comment la tenue est choisie

La température T est celle de l’air **avant arrondi**. Les réglages vont de **10 à 35 km/h** par pas de 1 et proposent trois efforts. La valeur initiale est de 20 km/h avec effort modéré. Pour un vélo électrique, l’utilisateur estime l’effort réellement fourni avec l’assistance.

### Quatre conditions suffisent

| Condition | Elle est vraie dès que… |
|---|---|
| Exposition au vent | Vitesse du vélo ≥ 28 km/h **ou** vent météo ≥ 25 km/h. |
| Froid | T < 6 °C, **ou** T < 10 °C avec effort léger ou exposition au vent. |
| Tenue légère | T ≥ 19 °C, **ou** T ≥ 16 °C avec effort intense. |
| Protection pluie | Cumul actuel > 0 mm, **ou** code météo de 51 à 99 inclus, **ou** cumul horaire ≥ 0,2 mm, **ou** risque horaire ≥ 60 %. Un seul critère suffit. |

### Le haut · première ligne vraie

| Priorité | Test | Haut recommandé |
|---|---|---|
| 1 | Protection pluie | **Imperméable** |
| 2 | Tenue légère | **Maillot léger** |
| 3 | T < 13 °C ou exposition au vent | **Coupe-vent** |
| 4 | Tous les autres cas | **Manches longues** |

### Le bas et les mains · deux décisions séparées

| Élément | Règle |
|---|---|
| Jambes | Short si « tenue légère », pantalon long sinon. La pluie ne change pas cette règle. |
| Mains | Gants chauds si « froid ». Sinon, gants longs sous 15 °C. À 15 °C ou plus, aucune recommandation de gants affichée. |

> **Deux cas utiles** — À 19 °C sous la pluie, le résultat est imperméable et short. À 12,6 °C par temps sec avec peu de vent, l’écran affiche 13 °C et le conseil reste coupe-vent, car 12,6 est inférieur à 13.

Les seuils sont des choix du prototype dans `Ride.kt`. Ils ne proviennent ni des API ni d’une validation médicale. La durée du trajet, la sensibilité personnelle, le dénivelé et le contenu du placard ne sont pas pris en compte.

## Cas pratiques et messages de prudence

### Ce qui fait basculer le conseil

Les exemples partent d’un effort modéré, d’une vitesse de 20 km/h, d’un vent de 17 km/h et de 10 % de risque. Sauf indication, le ciel est dégagé et les cumuls sont nuls. Chaque ligne est indépendante.

| Air et variation | Confort | Haut | Bas · mains |
|---|---|---|---|
| 8 °C, réglages de départ | Frais à froid | Coupe-vent | Pantalon long · gants longs |
| 8 °C, effort léger | Froid | Coupe-vent | Pantalon long · gants chauds |
| 8 °C, vélo à 28 km/h | Froid | Coupe-vent | Pantalon long · gants chauds |
| 13 °C, risque 59 % | Frais | Manches longues | Pantalon long · gants longs |
| 13 °C, risque 60 % | Frais | Imperméable | Pantalon long · gants longs |
| 16 °C, effort intense | Doux | Maillot léger | Short · aucun gant indiqué |
| 19 °C, cumul 0,2 mm | Doux | Imperméable | Short · aucun gant indiqué |
| 27 °C, humidité 65 % | Chaud et humide | Maillot léger | Short · aucun gant indiqué |

### Dans quel ordre les messages s’ajoutent-ils ?

1. **Danger météo** — Codes 95 à 99, envisager de décaler le départ. Codes 56, 57, 66 ou 67, risque de verglas. Dès 45 km/h de rafales, un avertissement supplémentaire s’ajoute, même avec un vent moyen faible.
2. **Protection** — Si la protection pluie est active, veste imperméable respirante. Sinon, dès 30 % de risque, protection légère à emporter. Sinon, risque inconnu si absent, ou conseil contre le vent si coupe-vent.
3. **Confort** — Par froid, sous-couche thermique et oreilles protégées. Sinon, effort intense ou tenue légère entraîne un conseil d’aération. Sinon, sous 10 °C, protéger les oreilles. Dans les autres cas, couche respirante amovible.

### Pourquoi l’icône et la tenue peuvent différer

L’icône de précipitations apparaît pour les codes 51–99, un cumul actuel positif ou un cumul horaire d’au moins 0,2 mm. **Le risque seul** peut déclencher l’imperméable sans cette icône. Les codes 0, 1–2, 3 et 45/48 indiquent respectivement ciel dégagé, éclaircies, couvert et brouillard. Les codes 51–55 indiquent la bruine, 61–65 et 80–82 la pluie, 71–77 et 85–86 la neige. Les codes de gel et d’orage figurent ci-dessus.

Sans température, la tenue est indisponible. Sans vent, aucune plage de vent apparent. Un seuil dont la donnée manque ne se déclenche pas. Une valeur inconnue peut donc réduire la protection proposée.

## Radar 2 h · trois types d’images

La fenêtre s’étend de **maintenant − 1 h à maintenant + 1 h**. Le trait central indique l’heure courante à la minute. La vue 2 h s’ouvre par défaut et le dernier mode choisi est mémorisé.

### Exemple à 14 h 07, dernière observation à 14 h

| Libellé | Images disponibles dans cet exemple | Origine |
|---|---|---|
| Observé | De 13 h 10 à 14 h par pas de 10 min | Mosaïques radar de RainViewer. |
| Extrapolé | 14 h 10 et 14 h 20 si la mesure est exploitable | Déplacement calculé sur le téléphone. |
| Prévu | Cumuls 14 h 15–14 h 30, 14 h 30–14 h 45, 14 h 45–15 h et 15 h–15 h 15 | AROME-PI disponible ou grille régionale. Le dernier curseur est borné à 15 h 07. |

Le modèle reprend au premier cumul dont la fin dépasse la dernière extrapolation. Il peut donc y avoir un recouvrement temporel. Le cumul conserve sa durée de 15 minutes. L’animation change de source sans fusionner les deux cartes.

> **20 minutes depuis l’observation** — À 14 h 07, avec une dernière image de 14 h, il reste 13 minutes de projection. À 14 h 12, seule l’image de 14 h 20 reste à venir. À 14 h 20, sans image plus récente, le modèle prend le relais.

### Comment le déplacement est estimé

1. L’application assemble deux extraits de **192 × 192 pixels** centrés sur le départ, espacés d’exactement 10 minutes. Au zoom radar natif 7, un pixel représente environ 402 m à Bezons, soit environ 77 km de côté pour l’extrait.
2. Sur les **90 × 90 pixels** centraux, elle compare l’opacité des échos entre les deux images en essayant plusieurs décalages. La recherche couvre environ 10 km en 10 minutes, dans la limite de 32 pixels.
3. Elle conserve le déplacement donnant la meilleure corrélation normalisée, au-delà de **0,65**, si l’écart-type d’opacité atteint 10 sur 255 dans chaque fenêtre comparée. Une zone trop uniforme ou des données absentes empêchent la projection.
4. Le même déplacement est appliqué une fois pour +10 min et deux fois pour +20 min. Les échéances déjà passées sont retirées. La position et le zoom de la carte restent indépendants de ce déplacement.

Le score de corrélation mesure la ressemblance des images. Il ne donne pas une probabilité de pluie. Une averse peut se former, disparaître ou changer de direction. Un pixel transparent peut aussi signaler une absence de couverture.

## Radar 24 h · modèles et résolution

La vue 24 h utilise uniquement les prévisions. L’heure de départ sélectionnée positionne le curseur dans la fenêtre. Elle ne décale pas tout l’horizon de prévision.

### Ce que les modèles peuvent fournir

| Source via Open-Meteo | Portée indicative du fournisseur | Ce que demande l’application |
|---|---|---|
| AROME-PI France HD | Jusqu’à 6 h par simulation, pas 15 min, nouvelle simulation chaque heure | 25 horodatages espacés de 15 min. Seuls les cumuls complets sont retenus. |
| AROME France HD | Environ 2 jours, pas 1 h, nouvelle simulation toutes les 3 h | 29 horodatages horaires pour couvrir 24 h et terminer l’heure entamée. |
| Grille régionale | AROME Seamless dans le domaine prévu, sinon modèle automatique | 104 horodatages de pluie au quart d’heure et 26 horaires de nébulosité de 0 à 100 %. |

**Passage à l’heure entière.** Dans la vue 24 h, le mode 30 min additionne deux quarts d’heure. Le mode 1 h utilise directement le modèle horaire HD. En pas fin, si les quarts nécessaires pour finir une heure manquent, la bascule horaire se fait dès le début de cette heure. La portée fine peut être inférieure à 6 h. En repli régional seul, le pas sélectionné est conservé.

### Ce que le zoom révèle

La zone locale contient **25 × 17 points** espacés de 0,01°, soit environ 18 km de côté à Bezons. Les centres admissibles, arrondis au centième, vont de 37,58° à 55,32° N et de 11,88° O à 15,88° E. Le repère indique la valeur de la cellule centrale. La carte utilise une interpolation bilinéaire et un raccord progressif à la région.

La région comporte **9 × 9 points** espacés de 4, 12, 36 ou 108 km selon la zone visible. Les points sont lissés par moyenne pondérée des voisins dans un rayon de 1,65 maille, sur une image de 225 × 225 pixels. Le zoom de la carte va de 5 à 13 et démarre à 10. Agrandir n’ajoute aucune mesure.

### Cumul, intensité et couleur

**Intensité moyenne en mm/h = cumul en mm × 60 / durée en minutes.** Ainsi, 0,3 mm en 15 min donne 1,2 mm/h. Le libellé au repère reste à 0,30 mm. Les couleurs de prévision utilisent les seuils 0,06 · 0,3 · 0,7 · 1,5 · 3 · 8 · 15 mm/h, avec un dégradé dès 88 % de chaque seuil. Le brun signale une pluie inconnue.

La nébulosité est interpolée au milieu du créneau entre deux valeurs horaires. Les couleurs radar observées viennent directement de RainViewer. Elles représentent des échos radar et ne se lisent pas avec l’échelle des cumuls prévus.

## API, fréquence et stockage

### Les accès réseau de la 0.1.6

| Service et adresse HTTPS | Demande et limite utile |
|---|---|
| [Géocodage](https://open-meteo.com/en/docs/geocoding-api) · `geocoding-api.open-meteo.com/v1/search` | Dès 2 caractères, sur demande. Jusqu’à 6 résultats en français avec nom, région, pays et coordonnées. |
| [Météo](https://open-meteo.com/en/docs) · `api.open-meteo.com/v1/forecast` | Fiche avec fuseau automatique, valeurs actuelles, 1 h passée et 26 horaires demandés. Jusqu’à 24 cases dès l’heure en cours. L’API générale peut aller jusqu’à 16 jours selon les modèles. |
| [Cartes Météo-France](https://open-meteo.com/en/docs/meteofrance-api) · même adresse | Champs `precipitation` et, pour la région, `cloud_cover`. Modèles `meteofrance_arome_france_hd`, `meteofrance_arome_france_hd_15min` et `meteofrance_arome_seamless`. |
| [Radar RainViewer](https://www.rainviewer.com/api/weather-maps-api.html) · `api.rainviewer.com/public/weather-maps.json` | Lecture de `radar.past` uniquement. Au plus 13 images uniques datant de 3 h au plus, puis sélection de l’heure passée. |
| [Tuiles radar](https://www.rainviewer.com/api/color-schemes.html) · `tilecache.rainviewer.com` | Chemin du manifeste suivi de `/512/{z}/{x}/{y}/2/1_1.png`. PNG de 512 px, palette Universal Blue, lissage et neige. |
| [Fond OSM](https://www.openstreetmap.org/copyright) · `tile.openstreetmap.org/{z}/{x}/{y}.png` | Tuiles de 256 px affichées par MapLibre Android 11.13.5. Les indices z, x, y désignent le zoom, la colonne et la ligne. |

### Fraîcheur et vie privée

- **Fiche météo** — Contrôle chaque minute au premier plan. Actualisation après 30 min, sur demande ou selon le changement d’heure et la validité. Relecture du cache jusqu’à 6 h, avec un horizon qui peut raccourcir.
- **Carte** — Grille régionale renouvelée au quart d’heure. Dernière grille HD conservée jusqu’à 3 h. Le manifeste radar est relu toutes les 2 à 10 min en vue 2 h active. Une actualisation du téléphone ne garantit pas une nouvelle simulation.
- **Volume** — 81 points régionaux + 425 locaux = 506 points pour un premier chargement complet. Le limiteur interne réserve au plus 590 points cartographiques sur 61 s. Les [quotas réels](https://open-meteo.com/en/pricing) dépendent du fournisseur.
- **Position** — Recherche de ville ou position réseau Android approximative, arrondie à 0,01° et arrêtée après réception ou 12 s. Les services reçoivent la recherche, les coordonnées ou les zones de cartes selon l’appel. Lieu, réglages et caches restent stockés localement. Aucun appel à OpenAI pour calculer la tenue.

**Traçabilité** — `Weather.kt` et `WeatherModel.kt` pour la fiche, `Ride.kt` et `MainActivity.kt` pour les conseils, `Radar.kt`, `Nowcast.kt`, `RadarData.kt`, `RainForecast.kt`, `Arome.kt` et `RainImage.kt` pour la carte. Voir aussi la [correspondance AROME-PI](https://github.com/open-meteo/open-meteo/blob/564ec0ceede6563d4faa8bae96673f9267e04c6f/Sources/App/MeteoFrance/MeteoFranceDomain.swift#L142-L153).
