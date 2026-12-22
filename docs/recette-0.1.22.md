# Bike Weather 0.1.22 · Libellés, Stories et recette

Android 8 et versions ultérieures · ARM64 · code 27 · version validée sur téléphone.

[Classeur de suivi et résultats](BikeWeather-0.1.22-UAT.xlsx) · [Recette 0.1.20](recette-0.1.20.md) · [Guide des avatars et de l’export MP4](recette-0.1.19.md)

## Modifier uniquement le lien d’Aujourd’hui

Dans Android Studio, ouvrir [strings_today.xml](../src/main/res/values/strings_today.xml) et rechercher `today_avatar_link`. Pour afficher « Personnaliser » sous la cycliste, remplacer la ligne existante par celle-ci.

```xml
<string name="today_avatar_link">Personnaliser</string>
```

Pour revenir au texte partagé, remettre `@string/avatar_link` entre les balises. Le lien de Trajet utilise `trip_avatar_link`. Les deux liens pointent par défaut vers `avatar_link` dans [strings_avatar.xml](../src/main/res/values/strings_avatar.xml). Le bouton classique et le titre de la fenêtre utilisent `avatar_title`.

Après modification, reconstruire l’application et comparer les deux onglets. Les MP4 déjà enregistrés conservent leurs textes.

## Où trouver les autres textes ?

Les fichiers sont dans [src/main/res/values](../src/main/res/values). Android les regroupe dans les mêmes ressources `R.string` et `R.array`.

| Fichier | Contenu |
| --- | --- |
| `strings.xml` | Nom, onglets, actions, réglages, unités communes et crédits |
| `strings_today.xml` | Accueil, départ et sections de la tenue |
| `strings_avatar.xml` | Éditeur, teintes, coiffures, casques et vélos |
| `strings_weather.xml` | Météo, vent, points cardinaux, air et polluants |
| `strings_outfit.xml` | Vêtements, confort, effort et conseils |
| `strings_trip.xml` | Adresses, itinéraire, durée et étapes |
| `strings_week.xml` | Prévisions et détails des sept jours |
| `strings_radar.xml` | Périodes, légende et provenance des images |
| `strings_story.xml` | Messages, aperçu, export et textes de la vidéo |
| `strings_errors.xml` | Alertes, données manquantes et erreurs réseau |

Conserver les paramètres comme `%1$s` et `%2$s`. Dans un format dynamique, `%%` donne un seul signe % à l’écran. Garder l’ordre des listes d’avatar pour préserver les choix enregistrés. Les clés des préférences, les champs des API et les noms de calques Lottie restent dans le code.

Dans Compose, utiliser `stringResource` ou `stringArrayResource`. Hors Compose, [Labels.kt](../src/main/java/fr/bikeweather/Labels.kt) fournit les textes aux modèles et au rendu. Les tests JVM chargent le XML via `ResourceFixture`. Si un fichier supplémentaire est créé, adapter la liste de cette classe.

## Partager une Story depuis la 0.1.21

1. Dans **Aujourd’hui**, choisir une heure sur 24 h. Dans **Trajet**, préparer la sortie et ouvrir **Météo et tenue**. Toucher **Partager ma sortie** sous la tenue.
2. Choisir **Je pars rouler !**, **Qui vient avec moi ?** ou **Ma tenue du jour**. L’invitation propose de répondre en privé. La dernière option illustre les vêtements.
3. Choisir le paysage animé, sélectionner une photo ou en prendre une. Vérifier le cadrage et les détails privés visibles. La vidéo omet adresses et coordonnées.
4. Toucher **Voir l’aperçu**. Relire le MP4 vertical muet de 12 secondes. Utiliser **Modifier**, **Revoir** ou **Fermer** selon le besoin.
5. Pour conserver une copie, utiliser **Enregistrer le MP4**. Pour choisir une application, utiliser **Partager la Story**. L’ouverture du sélecteur Android ne confirme ni l’envoi ni la publication.

## Contrôles de régression

- **Aujourd’hui** — vérifier la date après minuit, le signe % et les unités. Le même créneau couvre les 12 secondes sans distance ni itinéraire.
- **Trajet** — vérifier la distance et les passages à 0, 4 et 8 secondes. L’étape consultée à l’écran ne limite pas la vidéo à cette étape.
- **Avatar et tenue** — vérifier l’avatar sauvegardé, les libellés sous les deux animations et les recommandations.
- **Semaine et Radar** — ouvrir un jour, lire les cumuls et rafales puis distinguer observations, extrapolations et prévisions.
- **Export** — vérifier les crédits, les valeurs absentes et l’avertissement de prévisions anciennes. Annuler sans publier.

## Résultats

La 0.1.20 corrigée et la 0.1.22 ont reçu une validation globale sur téléphone. Pour la 0.1.22, les rapports de compilation indiquent 82 tests JVM réussis, sans échec, erreur ni test ignoré. Les tests Android ont été compilés sans exécution instrumentée. Le contrôle des ressources de l’APK a retrouvé les 393 chaînes et 8 tableaux des dix fichiers. Le classeur distingue les résultats constatés des essais individuels encore à confirmer.
