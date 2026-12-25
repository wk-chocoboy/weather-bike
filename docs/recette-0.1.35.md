# Bike Weather 0.1.35 · code 41

L’utilisateur a validé l’APK ARM64. Le [classeur](BikeWeather-0.1.35-UAT.xlsx) sépare les contrôles réalisés et les étapes encore ouvertes sur Google Play. Le code 40 ciblait l’API 35 et Google Play a bloqué sa diffusion.

## Contrôles effectués

- Android SDK 36 pour la compilation et la cible, minimum 26. Gradle 8.11.1 et Build Tools 35.0.0 conservés.
- 83 tests Debug et 80 Release réussis, contrôle Lint de publication réussi. Les nouveaux tests couvrent la langue de repli, les dates, les heures et la correspondance des clés, tableaux et paramètres de formatage.
- APK ARM64 signé avec le même certificat Debug que le code 40. Le compteur API et le fournisseur App Check Debug sont présents uniquement dans cette variante. L’AAB Release non signé contient Play Integrity et cible PROD.
- Alignement ZIP 16 Ko vérifié sur l’APK. Les segments de chargement des bibliothèques ARM64 et x86_64 du bundle sont alignés à 16 Ko. MapLibre reste à 4 Ko sur les deux architectures 32 bits. Aucun test matériel sur un appareil à pages de 16 Ko.

## Parcours à rejouer

1. Mettre à jour Bike Weather Test et vérifier les préférences. Dès Android 13, changer la langue dans les paramètres de l’application. Sur les versions antérieures, utiliser la langue système.
2. En français puis en anglais, vérifier les quatre onglets, les dates, les nombres, la tenue, le trajet et une Story exportée. Conserver les unités métriques. Vérifier les [liens publics](recette-0.1.34.md) et le retour depuis le navigateur.
3. Sur Android 16, contrôler les marges système, le geste Retour et la lisibilité en grand écran. Dans Debug, vérifier les compteurs et les boutons de diagnostic. Sur la piste interne Release, vérifier leur absence.

## Prochain envoi

Installer la plateforme SDK 36 puis [signer sous Windows](signature-android.md). Dans le brouillon de test interne, remplacer le bundle 40 par le 41 signé et vérifier la cible 36. Les avertissements sur les symboles natifs et la désobfuscation peuvent subsister. Vérifier le certificat de signature Google, Play Integrity et le relais PROD avant de valider le calcul des trajets. La soumission du code 41 reste à faire.
