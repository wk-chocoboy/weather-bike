# Bike Weather 0.1.28 · Départ intelligent

Android 8 et plus, ARM64, code 33. Version validée sur téléphone. Le [classeur de recette](BikeWeather-0.1.28-UAT.xlsx) distingue la validation globale des contrôles à répéter.

## Lecture du sélecteur

Dans Aujourd’hui, la barre sous chaque heure représente la qualité de toute la sortie au lieu sélectionné. Vert dès 85 points, violet dès 70, gris dès 50, orange en dessous. Le rouge avec avertissement signale un danger. Une heure non classée reste consultable sans barre.

Le bandeau distingue la fenêtre météo des départs compatibles sur fond vert pâle. La sélection reste sombre. Pour une fenêtre de 13 h à 15 h, une sortie de 2 h doit partir à 13 h. Le bandeau affiche alors « Meilleur départ ». Le bouton Choisir lance le défilement. Les paramètres seuls ne changent pas la sélection.

## Règles à ajuster dans DepartureRules.kt

- Le calcul local compare 24 départs. Deux heures supplémentaires couvrent les sorties de 3 h en fin de fenêtre. La première sortie commence maintenant. La borne de fin est exclue.
- Pluie 30 points, vent météo 20, rafales 10, confort progressif 25, luminosité 10 et AQI européen 5. Le vent apparent intervient dans le confort. En l’absence d’AQI, les autres points sont ramenés sur 100 et le bandeau signale l’air non évalué.
- Score final de 60 % de la moyenne pondérée par le temps passé dans chaque heure et 40 % de la note minimale. Dès 70, retenir les départs à trois points au plus du maximum, privilégier la plus faible variation puis le premier départ. Regrouper les voisins consécutifs admissibles.
- Une probabilité de pluie supérieure à 70 %, un cumul horaire d’au moins 1 mm, des rafales dès 35 km/h ou un AQI supérieur à 60 plafonnent la note à 69.
- Exclusion prioritaire pour orage, risque de verglas, vent dès 35 km/h, rafales dès 45 km/h, pluie dès 5 mm/h, température de −5 °C ou moins ou de 35 °C ou plus, AQI supérieur à 80. Ces seuils sont indicatifs.
- Une couverture météo insuffisante empêche le classement. Dès 30 min sans actualisation, la suggestion est suspendue.

## Contrôles

92 tests JVM réussis. APK signé avec le même certificat que la 0.1.27. Le test Android de Choisir a été compilé sans exécution sur émulateur.

Pour les prochaines régressions, comparer 30 min, 2 h et 3 h, modifier la vitesse et l’effort, puis vérifier le passage à demain et la tenue après sélection. Tester aussi les états sans départ favorable et hors connexion.
