# Bike Weather 0.1.19 · Guide et recette

Android 8 et versions ultérieures · ARM64 · code 24 · version validée sur téléphone.

[Classeur de suivi et résultats détaillés](BikeWeather-0.1.19-UAT.xlsx) · [Recette précédente publiée](recette-0.1.13.md)

## Retrouver son avatar

Dans Aujourd’hui ou Trajet, ouvrir **Mon avatar**. Choisir femme ou homme, une des cinq teintes de peau, la coiffure et sa couleur. Les deux avatars proposent queue de cheval, cheveux courts et carré. Choisir ensuite le casque (urbain ou sport), le vélo (ville ou route) et leurs couleurs.

Enregistrer, puis relancer l’application. L’avatar enregistré localement doit apparaître dès le premier affichage et rester identique dans Trajet et la Story. La météo continue de déterminer la tenue. Vérifier aussi qu’annuler une modification conserve le choix précédent.

Avec un imperméable, observer l’épaule sur un cycle de pédalage complet. Le carré doit suivre le buste et rester visible devant la veste et le bras. Refaire le contrôle avec les deux avatars et une tenue légère.

## Partager une sortie prévue

1. Dans Trajet, calculer un itinéraire avec la clé openrouteservice configurée et choisir le départ. Ouvrir **Météo sur le trajet**, puis **Voir ma tenue** et **Créer une Story**.
2. Choisir le paysage animé ou une photo prise ou sélectionnée sur le téléphone. Vérifier le cadrage vertical et les détails privés visibles sur la photo.
3. Lire le MP4 avant partage. Comparer date, distance, heures locales, températures, pluie, vent et tenue au trajet. Le mini-vélo parcourt un tracé schématique. Chaque étape dure quatre secondes. Vérifier le changement de jour, les valeurs absentes (—) et l’avertissement si les prévisions datent d’au moins 30 minutes ou si leur ancienneté est inconnue.
4. Enregistrer une copie ou choisir une application dans la feuille de partage Android. Tester l’annulation et, en l’absence de cible compatible, l’enregistrement local. Pour confirmer la réception, relire la vidéo côté destinataire lors d’un essai autorisé. L’ouverture de l’éditeur ne confirme aucune publication.

Le rendu local réutilise les prévisions chargées et l’animation Lottie. Media3 produit un MP4 H.264 muet de 720 × 1280 pixels à 30 images/s. Android transmet la vidéo via ACTION_SEND et un accès temporaire en lecture FileProvider. La cible gère l’envoi.

Le visuel omet adresses, coordonnées et tracé réel. Une photo peut toutefois révéler un lieu. Les vidéos temporaires de plus de 24 h sont nettoyées lors d’un export ultérieur. Les copies enregistrées restent sous le contrôle de l’utilisateur. Conserver les crédits Open-Meteo (CC BY 4.0), openrouteservice.org et © OpenStreetMap contributors. Revoir les conditions commerciales avant monétisation.

## Résultats et portée

| Version | Retour sur téléphone |
| --- | --- |
| 0.1.14 | Pédalage confirmé et MP4 accepté dans l’éditeur de Story Instagram. |
| 0.1.15 | Essais du paysage animé et de la photo personnelle. |
| 0.1.16 | Mise en page avec date et crédits discrets validée. |
| 0.1.17 | Personnalisation introduite. Carré masqué sous la pluie et avatar par défaut visible au démarrage signalés. |
| 0.1.18 | Génération vidéo stable autour de 3,5 s avec photo et 4,3 s avec paysage sur le téléphone testé. Bras encore devant le carré. |
| 0.1.19 | Carré corrigé et version validée par l’utilisateur. |

Les 75 tests JVM réussis comprennent le contrôle de l’ordre des calques pour 36 combinaisons de hauts, coiffures et avatars. La validation globale laisse ouverts les essais individuels indiqués « À tester » dans le classeur. Les durées précédentes dépendent du téléphone et excluent l’envoi.
