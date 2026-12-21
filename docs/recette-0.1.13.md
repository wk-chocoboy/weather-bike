# Bike Weather 0.1.13 · Indicateurs météo

Version ARM64, code 18. La version corrigée a été validée globalement sur téléphone. Les calculs, les sources et les horizons de prévision restent ceux de la [0.1.12](recette-0.1.12.md).

## Vérifications visuelles

- **Trajet** — dans « Ma tenue à vélo », vérifier la goutte bleue, le vent turquoise et la feuille colorée selon le niveau de l’AQI. Toucher une ligne pour afficher les trois étapes.
- **Semaine** — comparer les symboles avec Aujourd’hui. La couleur de la feuille correspond au pic quotidien. Une valeur indisponible apparaît en gris.
- **Journée dépliée** — vérifier que Pluie et Couvert reprennent l’icône du jour. Les badges air, météo, cumul et rafales utilisent la même police semi-grasse de 12 sp. Ils se suivent et passent à la ligne quand la largeur disponible est insuffisante.

## Maintenance

Le composant Indicator dans AirUi.kt centralise les couleurs et la typographie. TripScreen.kt et Week.kt conservent les interactions sur les lignes parentes. Dans Week.kt, un seul FlowRow dispose les quatre badges.

66 tests JVM réussis sur la dernière correction. Compilation ARM64, signature et archive contrôlées. Les tests instrumentés ne sont pas inclus dans ce décompte.
