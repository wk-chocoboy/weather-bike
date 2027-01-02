# Bike Weather 0.1.38 · code 44

[Suivi Excel](BikeWeather-0.1.38-UAT.xlsx) · [Audit](../AUDIT_REPORT.md) · [Signature et Google Play](signature-android.md) · [Recette précédente](recette-0.1.37.md)

La V13 ARM64 de Bike Weather Test est validée par le propriétaire. Cette validation globale ne constitue pas un relevé individuel de chaque scénario.

## Recette ciblée V13

| Zone | Résultat attendu |
|---|---|
| Accueil | Icône du Store, crédits discrets et liens du menu compacts. Les diagnostics sont repliés en Debug et absents en Release. |
| Navigation | Aujourd’hui, Quand rouler ?, Trajet. Semaine s’ouvre par défaut avant les prochaines 24 h. |
| Aujourd’hui | Le résumé du profil et la date isolée sont retirés. Vérifier l’espace entre filtres, bulle et barres, puis le meilleur départ avant les deux actions. |
| Graphique commun | Sur Aujourd’hui, les prochaines 24 h et un jour choisi, changer de filtre à heure fixe. Contrôler la légende, la bulle blanche à trait violet fin et le raccord du trait vertical aux deux extrémités. |
| Mesures | Le filtre AQI reste jaune, les valeurs changent de couleur selon l’indice. Le vent affiche « 20 km/h · rafales 31 ». Du meilleur au pire, le score passe du vert foncé au vert clair, jaune, orange et rouge. |
| Position | Revenir après six heures avec la permission accordée, puis révoquée. Vérifier que le choix d’une ville interrompt la reprise automatique. |

**Contrôles V13** — 104 tests JVM Debug (résultats réutilisés par Gradle) et 101 Release réussis. Empreintes de 141 fichiers vérifiées. Tests instrumentés compilés, sans exécution sur appareil. Lint Release relève 0 erreur et 6 avertissements, dont 5 ressources inutilisées et la forme de l’icône de lancement. Vérifier le rendu de l’icône sous plusieurs masques Android et prévoir le nettoyage des ressources après validation.

## Contrôles locaux V2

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
