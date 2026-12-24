# Recette · Bike Weather Test 0.1.32 B

**Validé sur téléphone ARM64, code 38.** Le relais répond et le trajet se calcule sans saisie de TEST_TOKEN. La version A (37) avait confirmé l’autorisation App Check du téléphone.

## Reproduire le test

1. Restaurer les deux fichiers Firebase et compiler selon la section 8 du [guide Windows](../backend/dev/README.md). Installer la variante debug. Elle cohabite avec la 0.1.31. Pour conserver l’autorisation de la A, mettre à jour sans désinstaller avec la même signature.
2. Sur une installation neuve, relever le secret de débogage dans Logcat et l’enregistrer uniquement dans Firebase Test → App Check → Applications → Bike Weather Test → Gérer les jetons de débogage. Relancer et vérifier l’autorisation. Masquer le secret dans toute capture.
3. Vérifier le relais dans l’application. Ce contrôle ne consomme aucun appel HeiGIT.
4. Dans Trajet, rechercher deux lieux publics, par exemple République et Bastille à Paris. Sélectionner chaque résultat et lancer le calcul. Vérifier le tracé et la distance sans demande de code. Éviter les essais répétés pour préserver le quota.

## Résultats et limites

- 79 tests JVM réussis. Les 14 scénarios locaux du Worker passent avec le fournisseur simulé.
- La validation manuelle couvre le trajet en développement. La suite instrumentée complète et Play Integrity en distribution Play restent à vérifier.
- [Suivi Excel](BikeWeather-0.1.32-UAT.xlsx) · feuille Relais dès la ligne 13. [Architecture et quotas](architecture-reseau.md).
