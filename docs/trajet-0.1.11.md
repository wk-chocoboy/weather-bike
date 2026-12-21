# Trajet · 0.1.11 validée sur téléphone

## Distribution et confidentialité

La version standard construite depuis le dépôt demande une clé personnelle à la première utilisation de Trajet. Les autres onglets fonctionnent sans cette clé. Le secret réseau du cloud sert aux tests HTTPS et ne participe pas à la compilation.

La copie personnelle ARM64 testée sur téléphone ouvre directement le choix des lieux. Sa clé intégrée est récupérable à partir de l’APK. Conserver le ZIP et l’APK privés, hors de Git. En cas d’exposition, révoquer la clé chez HeiGIT et utiliser une nouvelle clé dans la version standard. Pour une diffusion publique, revoir les licences et la protection des accès.

## Premier essai avec l’APK standard

1. Créer un compte via [openrouteservice](https://openrouteservice.org/sign-up/). Dans le tableau de bord HeiGIT, créer une clé personnelle Standard gratuite pour la recherche d’adresses et les itinéraires.
2. Extraire le ZIP sur le téléphone ARM64 et ouvrir l’APK pour mettre à jour la 0.1.10. Dans **Trajet → Ajouter ma clé openrouteservice**, coller la clé seule et enregistrer. La première recherche vérifie l’accès.
3. Choisir deux adresses précises en validant chaque recherche. Le dernier lieu d’Aujourd’hui reste approximatif. Vérifier le tracé, zoomer, inverser le trajet, modifier l’heure et la vitesse. Comparer **Météo sur le trajet** et **Voir ma tenue**.
4. **Gérer ma clé** permet de remplacer ou retirer la clé. **Effacer le trajet** supprime les lieux et le tracé de la session.

## Recette de référence du 21 décembre 2026

Le propriétaire a validé la version sur son téléphone. Les chiffres ci-dessous proviennent des essais réseau avec le code de l’application. La météo et le tracé peuvent évoluer depuis cet essai.

| Lieux retenus | Distance | Durée à 20 km/h |
|---|---:|---:|
| Centre de Bezons → Grande Arche, Puteaux | 5 563,6 m | 17 min |
| Hôtel de ville de Bezons → Grande Arche de la Défense | 5 522,9 m | 17 min |

Pour reproduire le second trajet, sélectionner précisément les deux monuments dans les résultats. Lors du test, le centre-ville arrivait avant la mairie. Le tracé vélo comptait 274 sommets. Départ à 17 h 50, passage médian à 17 h 59 et arrivée à 18 h 07. Les probabilités horaires de pluie étaient de 90 %, 90 % et 100 %. La tenue principale comprenait une veste imperméable.

Le contrôle a combiné les 24 départs avec cinq vitesses (10, 15, 20, 25 et 35 km/h). Les 120 combinaisons ont produit les trois prévisions et un conseil. Le test automatisé du dépôt utilise le premier résultat de chaque recherche et vérifie les 24 départs à 10 km/h.

## Données et calculs

- `Trip.kt` interroge [HeiGIT](https://github.com/GIScience/openrouteservice-py/tree/819af3fb551b6f657cc7643f39ac588fb1f690e6/openrouteservice) via HTTPS. Une recherche validée appelle `/pelias/v1/search`. Un trajet envoie les deux coordonnées dans l’ordre longitude, latitude à `/openrouteservice/v2/directions/cycling-regular/geojson`. Inverser les lieux relance le routage pour tenir compte des sens de circulation.
- La distance fournie en mètres détermine la durée en minutes, arrondie au supérieur à vitesse constante. Les feux, les pauses et le relief peuvent modifier la durée réelle. Le point médian est interpolé à mi-distance du tracé cumulé. La carte MapLibre utilise les tuiles OpenStreetMap.
- Open-Meteo reçoit départ, milieu et arrivée arrondis à trois décimales dans une requête groupée. Chaque heure de passage estimée sélectionne l’intervalle météo correspondant, dans le fuseau d’affichage du départ. Le sélecteur couvre 24 départs, dont maintenant. Les prévisions sont horaires. Les conditions entre les trois points peuvent différer.
- `TripModel.kt` conserve le parcours en mémoire. La météo se renouvelle au changement d’heure ou après 30 minutes à l’écran. Changer le profil ou l’heure ne relance pas le calcul du tracé. `Ride.kt` applique les règles existantes au départ et tient compte des deux autres points pour les protections et alertes. Seule la durée de Trajet est automatique.

## Clé et tests

Dans la version standard, le téléphone garde la clé chiffrée avec Android Keystore. Aucun secret n’est inclus dans le code ou l’APK standard. Pour les tests cloud uniquement, ajouter le secret réseau `ORS_API_KEY` et lui donner pour destination HTTPS `api.heigit.org`. Autoriser aussi ce domaine dans le réseau et conserver `api.open-meteo.com`. Enregistrer et publier. Ne jamais coller la clé dans le chat.

- Suite hors ligne avec `./gradlew testDebugUnitTest lintDebug assembleDebugAndroidTest`.
- Tests réels avec `./gradlew -PliveApis testDebugUnitTest --tests fr.bikeweather.LiveTripTest` et les paramètres proxy du cloud si nécessaire. `threeWeatherPoints` vérifie la météo à coordonnées fixes. `realDirections` effectue deux recherches publiques, un tracé et une requête météo. Il est ignoré lorsque la clé manque.
- APK de test avec `./gradlew -I gradle/compact.gradle assembleRelease`. Signature locale de test, usage personnel uniquement.
