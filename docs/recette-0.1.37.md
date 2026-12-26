# Bike Weather 0.1.37 · code 43

[Suivi Excel](BikeWeather-0.1.37-UAT.xlsx) · [Signature Windows](signature-android.md) · [Recette précédente](recette-0.1.36.md)

## Validation de la V13

L’utilisateur a validé sur téléphone la V13 ARM64 de Bike Weather Test. V13 identifie cette itération de test. La version Google Play reste 0.1.37, code 43.

- Les trois onglets occupent la même largeur. Les cartes Pluie, Vent et Air ouvrent des graphiques horaires avec un repère relié à la barre sélectionnée.
- **Quand rouler ?** regroupe les prochaines 24 heures et la semaine. La grille de 80 dp garde sa place entre la date et le score, même sans recommandation. Les tirets signalent les données absentes.
- Le bouton de planification se trouve sous le graphique. Le lieu, la date et l’heure sont repris dans Trajet. Les actions de modification, de nouveau trajet et de partage sont regroupées sous la météo de l’étape.

## Contrôles de livraison

Les 90 tests unitaires Debug et 87 Release ont réussi. Les tests de planification couvrent notamment le passage au nouvel an, les changements d’heure, la réinitialisation du trajet et la couverture météo du dernier jour. La compilation des tests d’interface ne vaut pas exécution sur appareil.

Le bundle Release multi-ABI cible Android 16 (API 36), minimum Android 8 (API 26). Lint de publication et bundletool 1.17.2 ont validé la livraison. Le bundle reste à signer sous Windows.

## À vérifier sur la piste interne après signature

1. Installer le code 43 depuis Google Play en mise à jour du code 42. Contrôler les préférences et l’absence de diagnostics Debug.
2. En français puis en anglais, changer de ville. Choisir une heure depuis chaque carte météo. Vérifier le repère aux deux extrémités et la tenue associée.
3. Dans Semaine, comparer une journée favorable et une journée sans créneau. Vérifier les colonnes, l’AQI absent et le passage au détail du jour en heure locale.
4. Planifier depuis les prochaines 24 heures puis depuis une date ultérieure. Vérifier le départ, le jour et l’heure. Les départs dangereux restent bloqués dans la comparaison.
5. Calculer Tour Eiffel → Louvre via le relais PROD. Vérifier le départ, le milieu et l’arrivée. Essayer Modifier, la Story, puis Nouveau. Contrôler la destination vide et le retour au lieu initial.
6. Avant diffusion publique, réexaminer les déclarations Google Play et la politique de confidentialité.
