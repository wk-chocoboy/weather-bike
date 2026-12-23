# Bike Weather 0.1.29 · Quand rouler ?

La version corrigée ARM64, code 34, a été validée sur téléphone. Le quatrième onglet et la carte Pluie ouvrent désormais le comparatif. La branche `radar-actif` conserve la version 0.1.28 au commit `5022a6d`. Le code Radar reste présent dans le dépôt et son initialisation est différée.

## Fonctionnement

`WhenRide.kt` réutilise le [calcul de la 0.1.28](recette-0.1.28.md) et les prévisions du lieu choisi. La note porte sur toute la durée de sortie. Elle ne décrit pas les conditions le long d’un itinéraire. Le détail indique les conditions au départ, la tenue et le retour estimé.

`DeparturePicker` dans `MainActivity.kt` gère le toucher et le défilement dans les deux onglets. La comparaison reste locale. « Planifier un trajet » transmet le même instant à Aujourd’hui et à Trajet. La valeur zéro correspond au départ immédiat. Trajet affiche ensuite l’heure dans le fuseau de son point de départ.

## Contrôles à rejouer

| Action | Résultat attendu |
|---|---|
| Ouvrir Pluie puis changer la durée | La comparaison se recalcule. À paramètres identiques, le conseil concorde avec Aujourd’hui. |
| Balayer les 24 h et toucher une barre | Le cadre et les détails suivent la sélection. Aucune ligne de flèches. Le bandeau ramène au conseil disponible. |
| Réduire la largeur puis augmenter la police | La légende tient sur une ligne avec des libellés courts puis un défilement horizontal si nécessaire. |
| Comparer sans planifier | Le départ d’Aujourd’hui reste inchangé. |
| Planifier pour demain avec et sans trajet existant | Trajet affiche le départ, conserve les adresses et reprend l’heure après calcul. Vérifier aussi Aujourd’hui. |
| Choisir un départ dangereux ou sans note exploitable | La planification est désactivée. |

## Vérifications de livraison

94 tests JVM réussis sur la version corrigée. Tests Android compilés sans exécution sur émulateur. Signature vérifiée par comparaison avec la première 0.1.29. La validation sur téléphone est globale, sans résultat individuel communiqué pour chaque scénario.
