# Bike Weather 0.1.38 · code 44

[Suivi Excel](BikeWeather-0.1.38-UAT.xlsx) · [Audit](../AUDIT_REPORT.md) · [Signature et Google Play](signature-android.md) · [Recette précédente](recette-0.1.37.md)

La V2 ARM64 de Bike Weather Test est validée par le propriétaire. Cette validation globale ne constitue pas un relevé individuel de chaque scénario.

## Contrôles locaux

- 102 tests JVM Debug et 99 Release réussis. Certaines règles sont testées dans les deux variantes.
- 16 scénarios DEV et 13 PROD simulés réussis dans backend/dev.
- Lint Release complet sans erreur ni avertissement. Tests instrumentés compilés, sans exécution automatisée sur téléphone.
- 141 bibliothèques contrôlées par comparaison SHA-256. Le workflow GitHub Actions utilise une configuration Firebase fictive et ne signe aucune publication.

Pour reproduire les contrôles depuis la racine sous PowerShell avec Java 17 ou 21 et Node 24, utiliser les configurations Firebase locales et les dépendances npm du relais installées.

```powershell
.\gradlew.bat verifyLibraries testDebugUnitTest testReleaseUnitTest compileDebugAndroidTestKotlin lintRelease
Push-Location backend\dev
node test.mjs
Pop-Location
```

En cas d’écart entre build/reports/libraries.sha256 et gradle/libraries.sha256, vérifier la provenance et les versions avant toute modification du fichier de référence.

## Passage au test interne

1. Vérifier la révision develop et le résultat des contrôles GitHub. Régénérer le bundle signé sous Windows selon le guide. Le bundle local non signé sert au contrôle technique.
2. Sur la piste interne, installer la mise à jour de la 0.1.37 depuis Google Play. Vérifier les réglages et l’avatar existants.
3. Vérifier la synchronisation des départs, les alertes et un départ à J+3. Tester les actions TalkBack sur les quatre graphiques.
4. Calculer un trajet via Play Integrity et le relais PROD. Tester la reprise de carte après verrouillage et le retour du réseau après mode avion.
5. Exporter une Story avec et sans photo. Tester Oublier le lieu en dernier car la confirmation efface aussi le trajet en cours.
6. Si le test interne est concluant, réutiliser le code 44 depuis la bibliothèque pour Alpha. La production reste une décision séparée.
