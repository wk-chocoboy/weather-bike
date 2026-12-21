# Bike Weather 0.1.7 · Choisir sa tenue

Dans les réglages du trajet, indique la vitesse moyenne, l’effort, la durée de 15 à 180 min et ta sensibilité au froid. La mise à jour conserve les anciens réglages de vitesse et d’effort. La durée initiale est de 30 min et la sensibilité moyenne. À vélo électrique, estime l’effort fourni avec l’assistance active.

## Lecture des trois rubriques

- **À porter** rassemble le haut, les jambes, les mains et les autres couches au départ. La veste de pluie remplace le coupe-vent tout en laissant visibles les vêtements à porter en dessous.
- **À emporter** couvre les risques du créneau et les évolutions prévues avant l’arrivée, par exemple une veste compacte pour une averse ou des jambières si la température baisse.
- **Facultatif** propose les compléments utiles selon ta sensibilité. Un équipement déjà porté ou emporté disparaît de cette rubrique.

S’il fait froid au départ et qu’une averse est possible plus tard, la tenue peut associer un coupe-vent à porter et un imperméable à emporter. Si ta veste est à la fois coupe-vent et imperméable, une seule suffit.

La météo horaire reste celle du point de départ. Le calcul part de l’heure courante pour « Maintenant » ou de l’heure sélectionnée pour un départ futur. Un trajet de 30 min à 8 h 45 tient compte des créneaux de 8 h et 9 h. Un départ à 8 h 30 pour la même durée ne couvre que le premier créneau. Le dernier créneau peut n’être couvert qu’en partie. Un message signale si la prévision s’arrête avant l’arrivée. Le radar reste indépendant.

## Repères expérimentaux

| Situation | Conseil |
|---|---|
| Air sous 6 °C | Sous-couche thermique, maillot isolant, collant thermique, gants chauds, sous-casque, tour de cou et chaussettes chaudes. |
| Air sous 10 °C | Aux réglages usuels, manches longues, sous-couche, pantalon long, protection des mains, oreilles et pieds. L’effort léger, le profil frileux ou une forte exposition renforcent la protection. Surchaussures dès 60 min ou pour le profil frileux. |
| Air sous 13 °C et ressenti sous 6 °C | Protection renforcée des extrémités. Sous-couche thermique sauf effort intense, si le froid ne l’impose pas déjà. Sans ressenti, la température de l’air reste la référence. |
| Vent et vitesse | Coupe-vent sous 13 °C, à emporter en effort intense dès 6 °C si le vent reste limité. Exposition accrue dès 28 km/h à vélo, 25 km/h de vent ou 45 km/h de rafales. De 13 à moins de 19 °C, en cas d’exposition, emporter le coupe-vent. |
| De 16 à moins de 19 °C | Profil moyen et effort modéré, maillot léger et short avec manchettes et jambières. En effort intense ou pour un profil peu frileux à effort modéré, les protections amovibles deviennent facultatives. En effort léger, conserver les manches longues et le pantalon. |
| Dès 19 °C | Maillot léger et short. Mitaines en option. |
| Pluie | Imperméable si cumul actuel positif, code de 51 à 99 ou cumul horaire ≥ 0,2 mm. Pour un risque seul, l’emporter dès 30 %, le porter dès 60 % si l’air est sous 16 °C. À partir de 16 °C, le risque seul conduit à l’emporter. |
| Alertes | Orages, pluie verglaçante et rafales dès 45 km/h sur les créneaux du trajet. L’absence de données ne garantit pas de bonnes conditions. |

Les règles sont dans `Ride.kt`. Ce sont des repères de confort à calibrer sur tes trajets. Le ressenti fournisseur sert d’indice complémentaire, sans nouveau calcul de refroidissement. La durée ne permet pas de prévoir l’heure précise d’une averse. Aucun service supplémentaire n’est appelé.
