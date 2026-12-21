# Bike Weather 0.1.12 · Recette sur téléphone

Version de test ARM64, code 17. Installer par-dessus la 0.1.11 personnelle pour vérifier la conservation du profil.

| Écran | Essai | Résultat attendu |
|---|---|---|
| Aujourd’hui | Toucher le vent sous la température, puis choisir une autre heure | La direction indique la provenance du vent. Vent et rafales sont en km/h. Le départ, la pluie, l’AQI et la tenue suivent le choix. |
| Aujourd’hui | Descendre jusqu’aux trois cartes illustrées | La pluie ouvre le radar calé sur maintenant. Vent et air ouvrent leurs détails horaires. |
| Aujourd’hui et Trajet | Balayer jusqu’aux deux extrémités, puis toucher une heure au milieu | Première heure à gauche, dernière à droite, cadre fixe au centre pendant le défilement intermédiaire. Aucun compteur. Créneaux entiers à l’arrêt. |
| Tenue | Comparer un départ sec et un départ pluvieux | Les groupes vides sont masqués. Facultatif est replié par défaut dans Aujourd’hui et ouvert dans Trajet. |
| Trajet | Calculer Bezons → La Défense, ouvrir Ma tenue à vélo et toucher chaque indicateur | Chaque maximum correspond aux valeurs disponibles aux trois heures de passage. Modifier la vitesse et vérifier les nouveaux horaires. Les données manquantes restent signalées. |
| Radar | Laisser boucler les vues 30 min, 1 h et 24 h, zoomer et dézoomer | Palette et légende de pluie communes. L’indication de source distingue observation, extrapolation et modèle. |
| Radar | Après 30 minutes dans un autre onglet, puis en arrière-plan, revenir à la vue 30 min | Vérifier l’âge de la dernière image et la source des premiers crans. En cas de repli, relever le message et tester Réessayer. |

## Repères techniques

- Le vent réutilise la météo horaire. L’AQI européen du trajet provient de CAMS via Open-Meteo. Une requête groupée accompagne la météo des trois points. Les changements de vitesse ou de départ réutilisent ces séries. Les maxima peuvent survenir à des étapes différentes. Le maximum de pluie ne représente pas la probabilité sur le trajet entier.
- Le radar revalide le manifeste RainViewer indépendamment du cache AROME. Deux images espacées de dix minutes sont nécessaires. Si les contours ne suffisent pas, le calcul cherche le mouvement des contrastes de luminosité moyennés sur 9 × 9 pixels. Ce traitement ne modifie pas les images affichées.
- La projection s’arrête 20 minutes après la dernière observation. Une image vieille de 7 minutes permet au plus 13 minutes de projection, soit jusqu’au cran +10 minutes dans la vue 30 min. Sans mouvement fiable, le modèle reste visible. La légende commune est qualitative.
