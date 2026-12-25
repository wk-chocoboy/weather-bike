# Recette Android 0.1.34 · code 40

La version de test ARM64 a été validée sur téléphone. Le site et les deux variantes Android sont contrôlés séparément. Le [classeur de suivi](BikeWeather-0.1.34-UAT.xlsx) détaille les résultats dans l’onglet Site 0.1.34. La [recette précédente](recette-0.1.33.md) conserve les essais des Workers et de la signature du code 39.

## Parcours à rejouer

1. Installer Bike Weather Test par-dessus le code 39. Le certificat Debug est identique. Refuser la localisation et ouvrir Confidentialité depuis la recherche de ville.
2. Dans les réglages du trajet, ouvrir successivement les trois liens. Revenir avec la touche Retour et vérifier les réglages. Sans application capable d’ouvrir le lien, l’URL doit apparaître temporairement.
3. Refaire le parcours en français et en anglais. La langue du téléphone détermine les pages ouvertes. Les boutons Android restent en français.

| Destination | Français | Anglais |
|---|---|---|
| Site | [Accueil](https://bike-weather.pages.dev/) | [Home](https://bike-weather.pages.dev/?lang=en) |
| Confidentialité | [Politique](https://bike-weather.pages.dev/confidentialite/) | [Privacy](https://bike-weather.pages.dev/privacy/) |
| Suppression | [Demande](https://bike-weather.pages.dev/suppression/) | [Request](https://bike-weather.pages.dev/delete-data/) |
| Mentions depuis le site | [Mentions légales](https://bike-weather.pages.dev/mentions-legales/) | [Legal notice](https://bike-weather.pages.dev/legal/) |

## Contrôles effectués

- Gradle hors ligne avec SDK 35. Lancer assembleDebug et testDebugUnitTest avec -Parm64Only, puis bundleRelease et testReleaseUnitTest sans ce paramètre. Les 80 tests Debug et 77 Release passent, ainsi que lintVitalRelease.
- APK fr.bikeweather.debug vers DEV. Bundle fr.bikeweather vers PROD avec les quatre architectures, sans signature d’envoi. Aucun changement de Worker.
- Site V1.1 sous Chromium mobile et ordinateur. Les quatre démonstrations, le menu et l’animation fonctionnent. Les huit adresses et cinq ressources répondent HTTP 200, un chemin inconnu renvoie 404. Vérifier Content-Security-Policy, Permissions-Policy, Referrer-Policy et X-Content-Type-Options. Le proxy a nécessité une exception de certificat dans Chromium, les requêtes curl ont conservé la vérification TLS.

## Avant Google Play

- Tester la réception d’une demande fictive et la procédure de suppression. Confirmer l’identification du responsable du traitement, les garanties de transfert et les déclarations de sécurité des données. Revoir la référence à la version 0.1.33 dans les politiques publiques.
- Renseigner le site et la politique ci-dessus dans Play Console. Utiliser la page de suppression des données une fois la procédure vérifiée. L’application ne crée aucun compte.
- [Signer le code 40 sous Windows](signature-android.md) puis vérifier Play Integrity sur la piste interne. Le dernier état connu du relais PROD est désactivé. Suivre le [guide PROD](../backend/dev/DEPLOIEMENT-PROD.md) avant de tester un trajet réel.
