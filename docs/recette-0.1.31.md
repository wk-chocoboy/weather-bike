# Bike Weather 0.1.31 · Trajet via Cloudflare

Version privée ARM64, code 36. Mise à jour signée avec le même certificat de test que la 0.1.30 V3. [Suivi Excel, feuille Relais](BikeWeather-0.1.31-UAT.xlsx).

## Validation

Sur téléphone, le testeur confirme le fonctionnement du relais dans Trajet et la conservation du code après redémarrage. Les temps ci-dessous viennent du navigateur et portent uniquement sur le calcul vélo après sélection des adresses.

| Trajet | HTTP | Distance | Points | Temps total | Dont échange avec HeiGIT |
|---|---|---:|---:|---:|---:|
| République → Bastille | 200 | 1,85 km | 84 | 83 ms | 64 ms |
| Bezons → La Défense | 200 | 5,55 km | 277 | 90 ms | 63 ms |

Les deux mesures ne permettent pas de prédire la latence Android. La suite JVM compte 79 succès et le Worker 15 scénarios simulés réussis. Les tests instrumentés Android ont été compilés sans exécution automatisée sur appareil.

## Activation et maintenance

1. Déployer le [Worker privé](../backend/worker/README.md). Conserver HEIGIT_API_KEY et TEST_TOKEN dans les secrets Cloudflare. Laisser le relais actif pendant les essais Android.
2. Installer en mise à jour. Dans Trajet → Activer le relais de test, saisir uniquement TEST_TOKEN. La vérification sur /v1/check ne contacte pas HeiGIT. Android chiffre le code avec une clé protégée par Android Keystore. L’ancien stockage de la clé personnelle reste isolé et inutilisé.
3. Relancer puis rechercher les lieux via /v1/search et calculer via /v1/route. Les adresses et coordonnées passent par Cloudflare et HeiGIT. Open-Meteo reçoit trois points arrondis. Le compteur local suit les tentatives de recherche et de calcul, sans comptabiliser la vérification du code.
4. Pour la régression, vérifier la durée à la vitesse choisie (17 min pour 5,55 km à 20 km/h), la météo aux trois points et la Story. Inverser deux fois le trajet dans la même heure en moins de 30 minutes pour vérifier le cache.
5. Dans Gérer le code, vérifier qu’un code refusé préserve le précédent. Le retrait volontaire efface le trajet. Tester une recherche hors connexion et vérifier que les autres onglets restent accessibles.

## Avant Google Play

Le relais de test limite chaque instance à dix recherches et cinq calculs sur 60 secondes. Plusieurs instances peuvent dépasser ces valeurs cumulées. Remplacer le code partagé et le formulaire de test, protéger les quotas globaux, contrôler les journaux et revoir les [conditions des fournisseurs](etude-api.md) avant diffusion.
