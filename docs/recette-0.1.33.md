# Recette 0.1.33 · code 39

**Validation sur develop.** L’APK Debug a été testé sur téléphone et l’AAB Release signé sur Windows. La validation fonctionnelle du relais PROD reste ouverte.

| Contrôle | Résultat observé |
|---|---|
| Téléphone ARM64 | Bike Weather Test affiche le compteur API et les vérifications App Check et relais. |
| Tests JVM hors ligne | 80 tests Debug et 77 Release réussis, dont le routage des deux opérations et la gestion du HTTP 503. |
| Inspection du bundle compilé | URL PROD et fournisseur Play Integrity présents. URL DEV, fournisseur Debug, compteur et ressources de diagnostic absents. |
| Signature Windows | Compilation réussie après correction du choix du JDK. Signature vérifiée, empreinte identique à la clé d’envoi. |
| Workers | 17 scénarios DEV et 13 PROD simulés réussis, dont le refus des jetons de l’autre projet. |
| Cloudflare | PROD seul déployé. GET / indique 0.1.33 et POST /v1/check renvoie 503 sans secret. |

## Prochain contrôle sur Google Play

1. Vérifier la [signature](signature-android.md) et enregistrer dans Firebase Production le certificat de signature Play. Configurer Play Integrity sans jeton Debug.
2. Contrôler les [budgets partagés](architecture-reseau.md) et suivre le [guide PROD](../backend/dev/DEPLOIEMENT-PROD.md) pour ajouter le secret. Attendre 401 sans jeton après activation.
3. Depuis la piste interne, vérifier l’absence des diagnostics et calculer un trajet entre deux lieux publics. Contrôler le refus des jetons DEV et le fonctionnement indépendant de Bike Weather Test.

[Suivi Excel · Relais, ligne 25](BikeWeather-0.1.33-UAT.xlsx) · [Recette précédente](recette-0.1.32.md)
