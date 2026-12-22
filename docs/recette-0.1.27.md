# Bike Weather 0.1.27 · Ma Story

Code Android 32 · ARM64 · Android 8 ou plus récent. Le propriétaire a validé le rendu sur téléphone. Le [classeur de recette](BikeWeather-0.1.27-UAT.xlsx) sépare les retours reçus des essais à répéter dans l’onglet **Ma Story**.

## Évolutions depuis la 0.1.22

| Version | Changement et retour |
| --- | --- |
| 0.1.23 | Titres harmonisés, miniature animée, aperçu vertical, départ et avatar modifiables. La miniature semble lente. |
| 0.1.24 | Pédalage accéléré de 10 % et miniature ciblant 24 images/s. Le fond sombre masque les rayons. |
| 0.1.25 | Rayons clairs et liseré de jante validés dans les Stories. |
| 0.1.26 | Les mêmes rayons manquent de contraste sur le fond clair d’Aujourd’hui. |
| 0.1.27 | Contour sombre et intérieur clair sur les deux roues. Rendu commun validé. |

## Parcours à vérifier

1. Dans Aujourd’hui, choisir une heure puis **Partager ma sortie**. Essayer les trois messages et les deux fonds. La miniature présente le départ. La toucher pour comparer la tenue, la date et la météo dans l’aperçu vertical.
2. Modifier le départ dans Ma Story, puis fermer. L’heure de l’onglet reste inchangée. À l’inverse, un avatar enregistré doit persister dans toute l’application.
3. Depuis Trajet, vérifier la distance, le mini-vélo et les conditions au départ, à mi-parcours et à l’arrivée. Les étapes changent à 4 et 8 secondes. Vérifier aussi Pause et Revoir.
4. Enregistrer le MP4, puis demander le partage sans changement. Le second appel doit réutiliser le fichier disponible. Changer de photo doit relancer l’encodage. Annuler la feuille Android sans publier.
5. Contrôler les rayons sur fond clair, paysage nocturne et photo. Comparer les deux roues dans l’aperçu et le MP4. Vérifier les crédits, l’indication de prévision ancienne si applicable et l’absence d’adresse ou de tracé réel ajouté. Une photo peut révéler un lieu ou un visage.

## Maintenance

- `Avatar.kt` applique les deux traits aux mêmes tracés Lottie dans `styleWheel`, avant mise en cache. Les deux roues partagent le style, indépendamment du fond. `AnimatedRide.kt` centralise le rythme dans `Pedaling`.
- `StoryLive.kt` vise 24 images/s en miniature et 25 en grand. Les cadences réelles dépendent du téléphone. `StoryOverlay.kt` dessine aussi les images du MP4 muet de 720 × 1280 à 30 images/s pendant 12 s.
- `StoryButton.kt` gère les choix et la photo. `StoryExport.kt` encode uniquement sur demande. Fermer Ma Story oublie la référence au dernier fichier. Pour laisser le destinataire le lire, les MP4 temporaires de plus de 24 h sont nettoyés au prochain export. Une copie enregistrée par l’utilisateur reste à sa disposition.
- Les titres utilisent la typographie Material dans `MainActivity.kt`. Pour les textes, consulter le [guide des ressources XML](recette-0.1.22.md) et `strings_story.xml`.

## Contrôles effectués

Compilation ARM64 et signature de test vérifiées pour la 0.1.27. Les 85 tests JVM ont réussi, dont les contrôles du cache, du rythme et des deux roues sur cinq tenues. Tests Android compilés sans exécution sur émulateur. La validation visuelle ne fournit ni mesure de cadence réelle ni preuve de publication sur un réseau social.
