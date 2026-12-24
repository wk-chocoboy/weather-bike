# Bike Weather · Choix des API avant diffusion sur Google Play

Étude initiale du 23 décembre 2026 · [0.1.29 validée](recette-0.1.29.md) · commit `4531e4a`. Les essais concernent la disponibilité des champs. Ils ne mesurent ni la justesse des prévisions ni les performances Android.

## Projection pour 1 000 utilisateurs mensuels · 0.1.30

Le compteur local estime les unités Open-Meteo. Avec 30 chargements complets à 3,8 unités, 4 trajets à 6,3 et 4 recherches à 1 par utilisateur, on obtient **143 200 unités par mois**. Doubler ces usages donne **286 400**, au-dessus de la marge de prudence proposée de 240 000 (80 % du plafond mensuel). Ces hypothèses ne mesurent ni les pics journaliers ni les économies réelles du cache. Les appels HeiGIT et les tuiles sont suivis séparément.

## Décision à prendre selon l’usage

**Recommandation actuelle — conserver Open-Meteo pour les essais personnels non commerciaux.** La version actuelle utilise son API hébergée pour la météo, la recherche de villes et l’air, y compris les prévisions aux trois points de Trajet. Quand rouler ? réutilise les prévisions chargées. Le remplacement de Radar évite ses appels dans le parcours normal. La [0.1.30](recette-0.1.30.md) retire le code Radar de main. La branche `radar-actif` conserve la version antérieure.

| Situation | Conduite recommandée |
|---|---|
| Usage personnel, évaluation et prototype | Garder l’offre gratuite dans les limites publiées. |
| Application publique sur Google Play, réellement sans but lucratif, sans abonnement ni publicité | Usage compatible en principe avec les exemples officiels. Respecter les quotas et crédits. |
| Lancement gratuit pour constituer une audience avant monétisation | La finalité peut être commerciale ou promotionnelle dès le lancement. Demander une confirmation écrite avant diffusion ou choisir une offre compatible. |
| Application payante, publicité même facultative, abonnement, vente de personnalisation ou promotion commerciale | Prévoir une licence commerciale pour le service hébergé ou migrer avant cet usage. |

Les [conditions Open-Meteo](https://open-meteo.com/en/terms) ne font pas de la boutique le critère décisif. Les [tarifs](https://open-meteo.com/en/pricing) mentionnent l’évaluation et le prototypage. La licence [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) des données autorise la réutilisation commerciale avec attribution, mais ne donne pas accès gratuitement au service hébergé à des fins commerciales. Conserver les crédits, liens de licence et indications des transformations dans l’application et les exports concernés. Vérifier les sources additionnelles, notamment CAMS et GeoNames.

Au 23/12/2026, rester sous 600 appels par minute, 5 000 par heure et 10 000 par jour, avec un plafond affiché de 300 000 par mois. Vérifier les unités facturables des requêtes multi-lieux et multi-variables. Les anciennes projections de consommation du Radar étaient des simulations.

**Question à adresser à Open-Meteo** — Puis-je utiliser vos API gratuites Forecast, Air Quality et Geocoding pour une application Android publiée gratuitement sur Google Play, sans publicité, achat ni abonnement, si j’envisage une offre Premium ultérieure et m’engage à changer d’offre avant toute monétisation ?

## Essais réels du 23 décembre 2026

Deux points publics, Paris (48,8566 N, 2,3522 E) et Marseille (43,2965 N, 5,3698 E). Une réponse HTTP 200 par ville et par fournisseur. Les quatre réponses ont été contrôlées hors de l’application.

Le [moteur de départ](../src/main/java/fr/bikeweather/DepartureRules.kt) examine 24 départs et jusqu’à 3 h de sortie, soit 26 heures consécutives à couvrir. Une rafale ou une probabilité de pluie manquante empêche la notation normale. L’absence d’AQI permet une note recalculée sans ses 5 points. Ne jamais remplacer une donnée absente par zéro. Pour Trajet, vérifier séparément l’horizon variable et les heures de passage.

### MET Norway · Locationforecast 2.0

Requêtes publiques au format complet pour [Paris](https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=48.8566&lon=2.3522) et [Marseille](https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=43.2965&lon=5.3698). Ces liens renvoient les dernières prévisions. Le relevé analysé commence le 23 décembre à 14 h UTC et se termine le 2 janvier à 0 h UTC.

| Mesure | Paris | Marseille |
|---|---:|---:|
| Taille en octets | 63 547 | 64 296 |
| Points sur 226 h | 92 | 92 |
| Intervalles de 1 h puis de 6 h | 64 puis 27 | 64 puis 27 |
| Température, ressenti, humidité, vent et direction, nuages, UV, brouillard, cumul et symbole sur 1 h | 26/26 | 26/26 |
| Rafales, champ wind_speed_of_gust | 0/92 | 0/92 |
| Probabilité, champ probability_of_precipitation | 0/92 | 0/92 |

**Conclusion** — données insuffisantes seules pour le score actuel. Candidat pour les tendances à sept jours si les résumés acceptent le pas de six heures et les badges indisponibles. Aucun AQI européen dans ces réponses. Ne pas généraliser à toutes les régions.

[Conditions](https://github.com/metno/weatherapi-docs/blob/master/doc/TermsOfService.md) · [licence](https://github.com/metno/weatherapi-docs/blob/master/doc/License.md) · [variables](https://github.com/metno/weatherapi-docs/blob/master/doc/locationforecast/datamodel.md). Crédit MET Norway, données sous CC BY 4.0 sauf exception. Identifier le client avec un contact, limiter les coordonnées à quatre décimales, respecter Expires et If-Modified-Since, éviter les mises à jour inutiles en arrière-plan. Accord nécessaire au-delà de 20 requêtes/s pour toute l’application. Proxy recommandé.

### WeatherAPI · Prévisions sur trois jours

Deux appels HTTPS à `api.weatherapi.com/v1/forecast.json` avec les mêmes coordonnées, `days=3`, `aqi=yes`, `alerts=no`. À 15 h 42, heure de Paris, chaque réponse couvrait trois journées civiles du 23 au 25 décembre, soit 72 heures dont 57 à partir de l’heure en cours. Les valeurs suivantes sont les extrêmes prévus sur les 26 heures contrôlées par ville.

| Champ | Paris | Marseille |
|---|---:|---:|
| Température (°C) | 5,9 à 10,3 | 4 à 12,5 |
| Ressenti (°C) | 3,6 à 8 | 1,2 à 10 |
| Vent (km/h) | 10,1 à 15,1 | 8,3 à 25,6 |
| Direction (°) | 222 à 251 | 2 à 360 |
| Rafales (km/h) | 24,2 à 36 | 17,5 à 41,7 |
| Probabilité de pluie (%) | 15 à 29 | 6 à 15 |
| Cumul horaire (mm) | 0 à 0,01 | 0 |
| Humidité (%) | 69 à 92 | 52 à 74 |
| Nébulosité (%) | 29 à 99 | 6 à 91 |
| Indicateur jour/nuit et code météo | 26/26 | 26/26 |
| PM2,5, PM10, NO₂, O₃, SO₂ et CO | 26/26 chacun | 26/26 chacun |

**Conclusion** — les champs météo nécessaires étaient présents pour 52 heures sur 52. Le score Android n’a pas été exécuté avec ces données. Seuls les indices américain et britannique étaient fournis. Vérifier la méthode européenne, les unités et les éventuelles fenêtres de calcul avant d’envisager un indice local.

[Tarifs](https://www.weatherapi.com/pricing.aspx) · [inscription](https://www.weatherapi.com/signup.aspx) · [prévisions](https://www.weatherapi.com/docs/forecast-api/) · [air](https://www.weatherapi.com/docs/air-quality/). L’offre Free annonce 100 000 appels/mois, trois jours et un usage commercial autorisé. L’air est limité. Le forfait effectif des essais n’a pas été confirmé. L’essai Business initial de sept jours peut augmenter les droits. Vérifier aussi les droits de cache, de redistribution dans les Stories et les crédits avant intégration.

## Reprise avant migration

1. Confirmer le forfait Free après l’essai. Refaire les deux appels, vérifier les 26 heures continues, les champs de pluie et rafales, les six polluants et la consommation effective au tableau de bord. Tester un départ tardif et le changement d’heure. Garder les clés hors du dépôt, des APK, URL partagées et journaux.
2. Si ces contrôles passent, comparer WeatherAPI pour Aujourd’hui, Quand rouler ? et Trajet, puis MET Norway pour les jours 4 à 7. Tester les trois points du trajet, la cohérence entre les jours 3 et 4, les codes météo, la tenue et les alertes. Vérifier la recherche de villes séparément. Aucune migration décidée.
3. Mesurer les appels par utilisateur, y compris recherches et trajets. Avec 20 % de réserve, 80 000 appels/mois permettent théoriquement 2 666 utilisateurs à 30 appels ou 1 000 à 80 appels. Ces hypothèses ne garantissent pas un coût nul.
4. Avant diffusion, vérifier les quotas du compte et les conditions du forfait [openrouteservice](https://openrouteservice.org/plans/) pour les adresses et itinéraires. Conserver MapLibre sous réserve des notices et vérifier la [politique des tuiles OSM](https://operations.osmfoundation.org/policies/tiles/), notamment attribution, identification et cache. Aucun test de charge effectué.
5. Le [relais de développement](architecture-reseau.md) de la 0.1.32 B utilise App Check Debug et un compteur Durable Object. Le trajet sans code est validé sur téléphone. Avant diffusion, valider Play Integrity, isoler la production et vérifier les quotas cumulés de la clé HeiGIT. [Cloudflare Workers Free](https://developers.cloudflare.com/workers/platform/limits/) annonçait 100 000 requêtes/jour et 10 ms de CPU par invocation. Météo-France Open Data et CAMS en accès direct restent des pistes non testées.

Sources de l’étude initiale consultées le 23/12/2026. [Réponse de l’équipe openrouteservice](https://ask.openrouteservice.org/t/8164) sur l’usage commercial dans les limites du forfait Standard. Revoir les offres et archiver les réponses écrites avant publication.
