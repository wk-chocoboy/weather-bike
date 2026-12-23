# Bike Weather 0.1.30 · Sélecteur V3

Version ARM64, code Android 35, validée sur téléphone. Le [classeur de recette](BikeWeather-0.1.30-UAT.xlsx) distingue cette validation globale des contrôles à rejouer dans la feuille Départ.

## Sélecteur partagé

Aujourd’hui et Quand rouler ? utilisent DepartureComparison (WhenRide.kt) et DeparturePicker (MainActivity.kt). Le titre « Comparer les départs » reprend titleMedium. Le [calcul de la note](recette-0.1.28.md) reste inchangé.

1. À lieu, météo et paramètres identiques, comparer la même heure. Vérifier la note sans %, l’aide et la légende sur une ligne. Balayer les 24 h jusqu’à demain.
2. Contrôler le fond sombre de la sélection, le vert pâle des recommandations, la barre rouge et l’avertissement en cas de danger. Une note indisponible affiche un tiret.
3. Dans Aujourd’hui, modifier la durée puis choisir un départ. Vérifier la note et la tenue. Dans Quand rouler ?, explorer sans modifier Aujourd’hui, puis planifier pour demain et vérifier les heures dans Trajet et Aujourd’hui.
4. Vérifier les probabilités de pluie dans Trajet et Ma Story. La carte Pluie ouvre Quand rouler ?. Le code Radar est retiré de main. La branche radar-actif conserve l’ancien écran.

## Cache et compteur local

Dans la version de test, ouvrir Réglages → Mon trajet → Consommation des API. ApiUsage.kt compte les tentatives, erreurs comprises, par service, jour et mois sur cet appareil. Le compteur ne conserve ni adresse ni clé. Les [unités Open-Meteo](etude-api.md) sont estimées.

- Relever les totaux après chargement. Comparer les heures et changer la durée à données valides. Les compteurs météo doivent rester stables.
- Après un succès, actualiser deux fois en moins de deux minutes. Aucun nouvel appel météo attendu. Passé ce délai, une actualisation manuelle peut renouveler la météo. Le cache ordinaire dure 30 minutes et celui de l’air jusqu’à une heure. Les rafales proviennent des données horaires.
- Calculer A → B, inverser deux fois en moins de 30 minutes dans la même heure. Avec des données complètes aux trois points, le retour sur A → B réutilise le trajet et les prévisions. Les tuiles peuvent augmenter. Le cache en mémoire garde deux itinéraires et se vide en effaçant le trajet ou en changeant la clé.

## Contrôles de livraison

Le rapport Gradle de la version testée indique 76 tests JVM réussis, dont 7 pour le compteur et le cache. Les tests Android ont été compilés sans exécution sur émulateur. La validation téléphone ne quantifie pas les économies d’appels.
