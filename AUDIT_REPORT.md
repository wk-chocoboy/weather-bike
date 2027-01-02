# Bike Weather · Suivi 0.1.38 (44)

**V13 ARM64 validée par le propriétaire.** Les douze constats ont reçu une correction. Le score de 73/100 et les diagnostics ci-dessous décrivent exclusivement la 0.1.37. Aucune nouvelle notation de sécurité.

| Référence | Correction et preuve disponible |
|---|---|
| BW-01 | Décodage tolérant des préférences, tests des coordonnées et index invalides. |
| BW-02 | Décision commune de planification et contrôle au clic. Tests de danger, durée et péremption. |
| BW-03 | Opt-in Media3 localisé et chargement Lottie par API publique. Les 34 erreurs Lint ont disparu. |
| BW-04 | Choix par instant Unix, tests de changement de fenêtre et d’heure répétée. |
| BW-05 | Carte reliée au cycle de vie, tests de reprise et destruction unique. |
| BW-06 | Oubli du lieu, expiration et purge des médias temporaires. Tests de rétention. |
| BW-07 | Corps HTTP bornés, appels annulables, tests hors réseau. |
| BW-08 | Horloge et chargements injectables. Test de remplacement d’un trajet en attente. |
| BW-09 | Workflow de contrôle créé et 141 empreintes comparées au référentiel local. Vérifier le résultat distant après push. |
| BW-10 | Actions TalkBack sur les quatre graphiques. Confort réel à confirmer en test interne. |
| BW-11 | Filtrage par bornes de jour, calculs mémorisés et copies réduites. Tests des jours de 23 et 25 h. |
| BW-12 | Nettoyage des ressources, compatibilité photo et extensions KTX. Les 52 avertissements ont disparu. |

### Suivi V13

Le graphique partagé étend le périmètre de BW-10 à Aujourd’hui. Vérifier avec TalkBack le passage de minuit et le maintien de la sélection entre filtres. Pour la localisation, distinguer la préférence persistante des coordonnées temporaires. Vérifier sur appareil la révocation de permission, la reprise après expiration et l’oubli du lieu. Contrôler aussi la cohérence de la politique publique avant diffusion. Ces vérifications restent ouvertes, sans nouvelle notation.

**Contrôles V13** — 104 tests JVM Debug (résultats réutilisés par Gradle) et 101 Release réussis. Empreintes de 141 fichiers vérifiées. Tests instrumentés compilés, sans exécution sur appareil. Lint Release relève 0 erreur et 6 avertissements, dont 5 ressources inutilisées et la forme de l’icône de lancement. Vérifier le rendu de l’icône sous plusieurs masques Android et prévoir le nettoyage des ressources après validation.

**Contrôles V2** — 102 tests Debug, 99 Release et 29 scénarios locaux du relais réussis. Lint Release sans diagnostic. Les empreintes détectent les écarts avec le cache de référence, sans certifier la provenance initiale ni l’absence de vulnérabilités. Les tests instrumentés sont compilés. La validation globale du propriétaire ne remplace pas un profilage ni le contrôle du bundle signé sur Google Play. Voir la [recette](docs/recette-0.1.38.md).

---

# Bike Weather · Audit technique Android 0.1.37 (43)

**Référence** — branche locale `develop`, commit `f182fae`, V13 validée sur téléphone et fonctionnement en test interne confirmé par le propriétaire. Ces retours concernent la version livrée. Aucun test sur téléphone n’a été réalisé pendant cet audit.

## 1. Décision

**73/100. Poursuivre le test fermé avec surveillance. Différer le feu vert production.** Le contrôle complet `lintRelease` échoue dans Story. Les tests unitaires et les contrôles du relais réussissent. Aucune faille critique démontrée dans le périmètre examiné. Le résultat de Lint bloque un processus qualité exigeant une exécution sans erreur. Il ne prouve ni un refus de Google Play ni un plantage en exploitation.

Maturité technique intermédiaire. Les règles métier sont bien testées, mais certains états dépendent de la durée de vie de l’écran et les décisions de planification diffèrent selon le point d’entrée. Maturité sécuritaire satisfaisante sur les contrôles visibles, à confirmer en exploitation. La vérification côté serveur, les quotas, la séparation des variantes et la minimisation des permissions sont de vrais points forts. La configuration déployée et la rétention effective des données restent à vérifier.

| CRITICAL | HIGH | MEDIUM | LOW | INFO | Total |
|---:|---:|---:|---:|---:|---:|
| 0 | 0 | 9 | 3 | 0 | 12 |

Les constats 01 à 10 constituent les dix priorités, regroupées par cause. Un diagnostic de bibliothèque répété dans plusieurs appels compte comme un seul sujet. Le classement mesure l’impact observé ou plausible, sans transformer une hypothèse en incident.

## 2. Couverture et méthode

Inventaire des 250 fichiers suivis et recherches ciblées. Application Android unique, 28 fichiers Kotlin principaux, 4 673 lignes, Jetpack Compose, AndroidView et MapLibre, Firebase App Check, OkHttp, HttpsURLConnection, Lottie, Media3, Worker Cloudflare et Durable Object. Les chemins Kotlin abrégés ci-dessous partent de `src/main/java/fr/bikeweather/`. Les lignes correspondent au commit audité.

- **Couverture forte sur pièces** — `build.gradle`, `settings.gradle`, propriétés du wrapper, exclusions Git, signature Windows, manifeste source et manifeste fusionné du bundle local non signé, XML de sauvegarde et de partage, variantes App Check, flux de localisation, données météo et trajet. Contrôles serveur ciblés dans `backend/dev/{api,auth,worker,config}.js`, configuration PROD et tests locaux. `backend/worker` est historique selon son README.
- **Couverture ciblée** — MainActivity, WeatherModel, Weather, DepartureRules, WhenRide, Week, HourlyChart, WeatherCards, AirUi, Trip, TripScreen, TripModel, TripMap, Labels, StoryButton, StoryExport, StoryPhoto, StoryOverlay et StoryLive. Lecture des branches sensibles, pas de revue ligne par ligne de tous les composants. Tests de planification, parcours Compose et inventaire des suites JVM. Vérification des contrats visibles dans le README et les documents de livraison.
- **Partiel ou non évalué** — animations, toutes les combinaisons de tenues, totalité des traductions et ressources, outils graphiques, anciens prototypes et historique Git. Pas d’accès aux réglages réels Play Console, Firebase, Cloudflare ou aux journaux de production. Pas d’essais réseau en direct sur les fournisseurs, de test intrusif, d’analyse de l’AAB signé localement sous Windows, de mesure CPU, mémoire, batterie, démarrage ou taux de crash. Aucun pourcentage de couverture de lignes déduit du nombre de tests.

### Contrôles exécutés

| Contrôle | Résultat et portée |
|---|---|
| `git status -sb`, `git log -1 --oneline`, `git ls-files`, recherches ciblées Git et rg | Dépôt initialement propre. Recherche par motifs de clés privées et jetons courants sur fichiers suivis hors documentation. Aucun résultat pour ces motifs. Aucun magasin de clés ou fichier Google Services identifié parmi les chemins suivis. Recherche non exhaustive. |
| `gradle --offline testDebugUnitTest testReleaseUnitTest lintRelease` | Tests initialement en cache. Échec de Lint complet, rapport XML analysé. Le contrôle restreint de publication effectué lors de la livraison ne couvrait pas ces erreurs. |
| `gradle --offline testDebugUnitTest --rerun testReleaseUnitTest --rerun` | Réexécution des deux tâches de tests pour écarter un simple résultat en cache. Debug 90/90, Release 87/87, zéro échec, erreur ou test ignoré dans les XML. 177 exécutions, avec des cas communs aux variantes. |
| `node test.mjs` depuis `backend/dev` | 16 scénarios DEV et 13 PROD locaux réussis. L’environnement simulé ne valide pas les déploiements. |
| `bundletool 1.17.2 dump manifest` via Java | Identifiant fr.bikeweather, code 43, minimum 26 et cible 36. Vérification des permissions et des composants exportés du bundle disponible. |
| Instrumentation et tests réels | 12 annotations de test repérées dans androidTest. Pas d’exécution sur appareil. Scénarios liveTest non activés. Pas de mesure de flakiness ni de couverture instrumentée. |

Gradle local déjà installé, hors ligne. Aucun outil installé, aucun envoi de code ou de secret à un analyseur externe. Seul livrable du dépôt, ce rapport. Les tâches Gradle ont produit leurs sorties habituelles ignorées par Git. Avant récupération du prompt complet, la sortie de Gradle et le manifeste extrait ont aussi été redirigés vers deux fichiers temporaires hors dépôt. Aucun fichier source, paramètre ou dépendance modifié. Aucun commit ni push. Budget monétaire et consommation exacte indisponibles.

## 3. Sécurité et architecture

Lecture défensive guidée par les familles OWASP MASVS et les vérifications MASTG applicables. Aucune certification ni validation de tous les contrôles.

| Domaine | Éléments probants et limites |
|---|---|
| AUTH et contrôles serveur | `backend/dev/auth.js:3–16` vérifie les jetons App Check avec jose, clés distantes, algorithme autorisé, émetteur, audience, application et dates. `api.js:48–80` impose HTTPS, méthode, type, taille, validation et quotas. `worker.js:14–28` emploie des paramètres SQL. App Check atteste l’application, sans identifier une personne. Aucun compte ou cycle de session utilisateur à auditer dans ces flux. Vérifier en console les identités autorisées et la révocation des jetons de test. |
| NETWORK et entrées | `Trip.kt:72–110` limite le relais, interdit les redirections, fixe 22 s par appel et renouvelle une fois après 401. `Weather.kt:29–44` fixe 8 s de connexion et 12 s de lecture. TLS plateforme, trafic clair désactivé. Aucun gestionnaire permissif observé dans les chemins examinés. Validation des coordonnées et recherche encodée côté relais dans `api.js:14–24`. Pas d’argument justifiant ici un épinglage TLS artisanal. |
| PLATFORM | Manifeste fusionné avec Internet, état réseau, localisation approximative et permission interne du récepteur. Pas de localisation précise ou en arrière-plan. Activité lanceur exportée et récepteur ProfileInstaller protégé par DUMP. FileProvider privé avec accès temporaire en lecture, chemins limités à deux sous-dossiers de cache. Voir `src/main/AndroidManifest.xml:2–18`, `src/main/res/xml/story_paths.xml:1`, `StoryButton.kt:270–275`. Pas de WebView ni de lien profond métier repéré. Tester la révocation de permission et les destinataires de partage. |
| STORAGE, PRIVACY et CRYPTO | Sauvegarde désactivée et exclusions de transfert dans `src/main/res/xml/data_rules.xml:1–13`. Lieu et réponses dans les préférences privées, sans chiffrement applicatif identifié. Localisation ponctuelle avec arrêt au premier résultat, à la pause ou après 12 s. Pas de base Android à migrer repérée. Aucun besoin démontré de conserver un secret métier local. Keystore réservé à un besoin défini par le modèle de menace. Pas de fuite explicite dans les logs principaux examinés. Observabilité désactivée dans `backend/dev/wrangler.prod.toml:7–8`, rétention réelle des tiers inconnue. |
| CODE, RESILIENCE et livraison | AGP 8.9.2, Kotlin et plugin Compose 2.1.20, Gradle 8.11.1, cible JVM 17. BOM Compose 2025.04.01, OkHttp 4.12.0, MapLibre 11.13.5, Lottie 6.6.7, Media3 1.5.1, App Check 19.0.0. Release Play Integrity, Debug distinct. Signature activée explicitement via environnement, mot de passe saisi de façon masquée. R8 et réduction des ressources non activés dans le bloc Release standard. Évaluer uniquement sur un bundle de comparaison avec tests carte, vidéo et SDK. L’obfuscation ne protège pas un secret. |

Le module unique est viable à cette taille. Les modèles Kotlin, le calcul du score, les tests de dates et les adaptateurs par variante permettent des évolutions progressives. Pas de cycle intermodule Gradle possible dans ce module unique. Aucun graphe complet des dépendances entre classes ou indice de complexité cyclomatique mesuré. Les usages de `!!` après filtrage ou dans les plages déjà évaluées ne sont pas assimilés automatiquement à des crashes. L’état Compose, les effets de reprise et les annulations explicites conviennent à plusieurs parcours. Aucun motif de généraliser StateFlow, une bibliothèque de navigation ou un conteneur d’injection à tous les écrans.

## 4. Registre priorisé

Effort relatif par sujet, de XS pour un changement très local à XL pour une refonte. Le niveau de confiance concerne le fait décrit. Les impacts conditionnels sont signalés séparément.

### BW-01 · Initialisation fragile des préférences
**Robustesse Kotlin · MEDIUM · CONFIRMED · S · régression faible**
`WeatherModel.kt:29–40`. Un index d’effort est lu directement dans les entrées de l’énumération. La présence du nom suffit à déclencher deux assertions de non-nullité et conversions numériques. Un ancien état incohérent peut empêcher la création du modèle à chaque ouverture. Aucune corruption observée sur téléphone. Utiliser un décodage tolérant, contrôler les bornes et valeurs finies, conserver les autres réglages et demander à nouveau le lieu si nécessaire. **Valider** par démarrage avec index inconnu, longitude absente, valeur invalide puis préférences valides.

### BW-02 · Planification incohérente selon l’écran
**Intégrité fonctionnelle · MEDIUM · CONFIRMED · S · régression moyenne**
`WhenRide.kt:99–125`, `MainActivity.kt:353–361,384–391`, `DepartureRules.kt:89–93,125–128`. Quand rouler désactive la planification en l’absence de score, y compris si un danger est détecté. Aujourd’hui transmet directement le départ au formulaire, y compris depuis ses détails. Le même horaire peut donc conduire à deux décisions différentes. La création d’un itinéraire ne garantit pas sa sécurité. Décider si l’action doit avertir ou bloquer, puis partager cette règle entre les points d’entrée et conserver la raison. **Valider** avec le même départ normal, dangereux, périmé et incomplet sur chaque écran.

### BW-03 · Lint complet en échec dans Story
**Qualité de livraison · MEDIUM · CONFIRMED · S · régression moyenne**
`StoryExport.kt:84,103–141`, `StoryOverlay.kt:12,189`. Le XML compte 31 erreurs UnsafeOptInUsageError pour Media3 et 3 RestrictedApi sur le cache interne de Lottie. Les 34 diagnostics relèvent de deux causes. Le build de distribution a pu réussir, mais le contrôle complet échoue et les mises à niveau sont fragiles. Encapsuler les API Media3 concernées, accepter explicitement leur statut au périmètre minimal et utiliser une API publique de chargement Lottie avec clé. **Valider** par lintRelease sans exclusion globale, aperçu et export MP4 avec et sans photo, annulation et nouvel export.

### BW-04 · Deux sources de vérité pour le départ
**Compose et intégrité · MEDIUM · PROBABLE · M · régression moyenne**
`WhenRide.kt:43–57`, `MainActivity.kt:102–104,179–187,343–355`. La comparaison mémorise un index local et ne synchronise que les sélections explicites dans les premières 24 h. La valeur initiale 0 signifie maintenant dans Aujourd’hui mais la recherche par instant dans Quand rouler peut choisir le meilleur créneau. Après changement de durée ou retour depuis un jour filtré, le bouton peut afficher un départ différent de celui attendu. L’intention produit reste à confirmer. Distinguer « maintenant », choix explicite et suggestion, identifier le choix par instant Unix. **Valider** avec navigation aller-retour, rotation, changement d’heure et départ au-delà des 24 h.

### BW-05 · Cycle de vie incomplet de la carte
**Android et performances · MEDIUM · CONFIRMED · S · régression moyenne**
`TripMap.kt:77–105`. La vue reçoit démarrage et reprise à l’entrée en composition, pause et arrêt à la destruction de l’effet. Une activité peut passer en arrière-plan sans quitter la composition. Le maintien de ressources est plausible, sans fuite mesurée. Relier les événements au LifecycleOwner et conserver une destruction unique. **Valider** en alternant accueil, reprise, rotation et retour, avec comptage des événements et suivi mémoire.

### BW-06 · Durée de conservation locale insuffisamment délimitée
**Vie privée · MEDIUM · CONFIRMED · M · régression moyenne**
`WeatherModel.kt:29,38–40,91–97,115–129,146–163`, `StoryButton.kt:43–54,183–189`, `StoryExport.kt:99–106,139–153`. Le lieu mémorisé survit au redémarrage. La limite de six heures du cache d’air contrôle la relecture. Elle ne garantit pas l’effacement. La fermeture nettoie la capture courante, mais après interruption le nettoyage des anciens fichiers dépend notamment d’une utilisation ultérieure ou du système. Des données privées peuvent rester plus longtemps qu’utile. Aucune divulgation démontrée. Distinguer lieu choisi durablement et position ponctuelle, proposer l’oubli du lieu et purger les fichiers expirés au prochain démarrage sans interrompre un partage. **Valider** après arrêt forcé, changement de ville et reprise sans ouvrir Story, puis avec un destinataire qui lit le média en différé.

### BW-07 · Lecture réseau intégrale et annulation différée
**Robustesse réseau · MEDIUM · POTENTIAL · M · régression moyenne**
`Weather.kt:29–39,65,76–85`, `Trip.kt:73–90,134–169`, `TripModel.kt:99–108,123–128,185`. Les appels bloquants sur IO lisent les réponses en mémoire via readText ou string. Les limites de la requête et les délais réduisent le risque, sans plafonner directement les octets décompressés en lecture. Annuler la coroutine ne ferme pas nécessairement l’appel en cours. Un changement rapide de lieu pourrait prolonger le trafic et accentuer la pression mémoire. Aucune saturation observée. Mesurer les tailles normales, borner la lecture par type de réponse et lier l’annulation à celle du transport. **Valider** avec réponses simulées lentes, volumineuses, interrompues, 429 et hors ligne. Vérifier que seule la dernière demande actualise l’écran et son cache.

### BW-08 · Orchestration difficile à tester isolément
**Architecture et maintenabilité · MEDIUM · CONFIRMED · M · régression moyenne**
`MainActivity.kt:91–216,336–406`, `WeatherModel.kt:105–137`, `TripModel.kt:72,112–128,147–195`. Navigation, calculs de départ et présentation se croisent dans le fichier d’activité de 616 lignes. Les modèles invoquent directement l’horloge et les fournisseurs. La longueur seule ne constitue pas un défaut. Le coût concerne les tests déterministes d’expiration, de retour d’écran et de réponses concurrentes. Extraire d’abord la décision commune de départ, puis passer une horloge et des fonctions de chargement à valeurs par défaut là où un test en a besoin. **Valider** par tests sans attente réelle, avec heure fixe, réponses dans l’ordre inverse et changement de fuseau.

### BW-09 · Contrôles de livraison peu reproductibles dans le dépôt
**Dépendances et CI/CD · MEDIUM · CONFIRMED · M · régression faible**
`gradle/wrapper/gradle-wrapper.properties:3–6`, `settings.gradle:1–14`, `build.gradle:56–81`, `signer-aab.cmd:27–35`. Somme de contrôle de distribution, versions directes déclarées, dépôts encadrés et verrou npm dans `backend/dev`. Aucun pipeline versionné identifié, ni verrou Gradle ou métadonnées de vérification des artefacts repérés. Une CI externe reste possible. L’écart entre Lint de livraison et Lint complet illustre le risque. Automatiser les deux suites JVM, les tests du relais et Lint complet sans clé de signature. Introduire séparément la vérification des dépendances après examen de leur provenance. **Valider** sur environnement propre, comparer les graphes résolus et vérifier que l’échec d’une étape arrête la livraison.

### BW-10 · Choix précis d’une heure sur petit écran
**Accessibilité Compose · LOW · POTENTIAL · S · régression faible**
`HourlyChart.kt:52–67`. Les 24 barres partagent une ligne, soit environ 13 dp de largeur visuelle chacune pour 320 dp utiles. La description, la sélection et le glissement sont utiles. La largeur visuelle ne démontre pas à elle seule une zone tactile insuffisante. Confirmer la facilité de sélection puis, si nécessaire, proposer des actions heure précédente et suivante avec annonce du score et de la date. **Valider** avec TalkBack, police à 200 %, première et dernière barre et changement de jour.

### BW-11 · Calculs répétés lors du rendu
**Performances · LOW · POTENTIAL · S · régression faible**
`TripScreen.kt:42–51`, `Week.kt:30–42`, `DepartureRules.kt:86–90,123–130`. Le filtre des heures Story formate des dates dans la boucle. Le calcul des fenêtres manipule des sous-listes avec drop. Le volume est borné et aucune saccade n’est établie. **Valider** d’abord par mesure des allocations et du temps de rendu sur une semaine complète en changeant de jour et de durée. Si le coût est significatif, extraire les invariants et réutiliser le calcul avec clés incluant instant, fuseau, durée et prévisions. Comparer les résultats avant et après sur les transitions horaires.

### BW-12 · Avertissements Lint à trier
**Qualité Android · LOW · CONFIRMED · S · régression faible**
`StoryPhoto.kt:5`, `src/main/AndroidManifest.xml:6`, `AvatarEditor.kt:31,40`, `StoryExport.kt:93`, rapport `build/reports/lint-results-release.xml`. Les 52 avertissements comprennent 38 ressources signalées inutilisées, 10 suggestions KTX et un cas de chaque type ExifInterface, UnusedAttribute, ModifierParameter et UseCompatLoadingForDrawables. Ils compliquent le repérage de nouvelles alertes. Vérifier les usages dynamiques et les variantes avant tout retrait. Examiner en premier la compatibilité des photos et leur orientation. **Valider** par comparaison des diagnostics, essais FR/EN, photos orientées et rendu des avatars sur API minimale et récente.

## 5. Tableau de bord

| Catégorie | Note /100 | Poids | Motif principal |
|---|---:|---:|---|
| Sécurité | 82 | 20 % | Défenses serveur et permissions limitées, rétention à préciser |
| Architecture | 72 | 7 % | Règles isolables, orchestration couplée |
| Maintenabilité | 68 | 14 % | Écrans dépendants de décisions dupliquées |
| Qualité du code Kotlin | 76 | 6 % | Modèles lisibles, décodage initial fragile |
| Qualité Android / Compose | 71 | 7 % | État, reprise et carte à consolider |
| Performances | 71 | 6 % | IO déportées, limites de lecture et calculs à examiner |
| Robustesse | 68 | 15 % | Délais et cache présents, restauration et annulation perfectibles |
| Intégrité des données | 77 | 7 % | Validations présentes, risque de décalage temporel |
| Tests | 82 | 7 % | Suites locales réussies, instrumentation à exécuter |
| Gestion des dépendances | 69 | 4 % | Versions explicites, vérification Gradle à renforcer |
| CI/CD | 45 | 3 % | Automatisation visible limitée au dépôt et aux scripts |
| Préparation à la production | 68 | 4 % | Test interne positif, Lint complet en échec |

**72,91 arrondi à 73/100**. Moyenne pondérée des appréciations techniques sur les contrôles observables. Les trois critères prioritaires représentent 49 %. Les notes évaluent la maîtrise des risques dans le code et les procédures visibles. Performances réelles, CI externe, couverture de lignes et exposition aux vulnérabilités publiées sont N/A. Aucune consultation de base d’avis de sécurité ni vérification exhaustive des transitives. L’absence de diagnostic sur une version ne garantit pas son innocuité. Aucun motif établi d’imposer un catalogue de versions ou une mise à niveau générale. Aucun contrôle Detekt ou Ktlint configuré repéré. Pas d’inventaire exhaustif du code mort, des imports ou des dépendances inutilisées.

## 6. Plan de remédiation

**P0 — Immédiat.** Aucun incident démontré justifiant une intervention d’urgence. L’échec Lint reste à résoudre avant le feu vert qualité.

| Priorité | Action et effort | Dépendance |
|---|---|---|
| P1 | 01 · Sécuriser la restauration des réglages, S | Aucune |
| P1 | 02 · Appliquer une décision identique aux deux écrans, S | Valider le comportement en cas de danger ou de données absentes |
| P1 | 03 · Corriger Media3 et Lottie, S | Aucune, tester les deux intégrations séparément |
| P1 | 04 · Stabiliser le départ choisi, M | Fixer la priorité entre suggestion et choix explicite avec 02 |
| P2 | 05 · Synchroniser la carte, S | Aucune, recette sur appareil |
| P2 | 06 · Encadrer la rétention, M | Définir la durée et les usages à préserver |
| P2 | 08 · Isoler horloge et chargements, M | S’appuyer sur les tests de 02 et 04 |
| P2 | 07 · Borner et annuler les lectures, M | Les simulations de 08 facilitent la preuve |
| P2 | 09 · Automatiser les contrôles, M | 03 pour rendre Lint obligatoire sur une base saine |
| P2 | 10 · Vérifier la sélection accessible, S | Essai TalkBack avant évolution |
| P3 | 11 · Optimiser les calculs, S | Seulement si le profilage le justifie |
| P3 | 12 · Trier les alertes, S | Comparer au bilan après 03 |

Les gains rapides se concentrent sur 01, 02 et 03. Le premier lot représente trois petites corrections et une intervention moyenne. La validation sur appareil peut coûter davantage que la modification du code. Pour 04, commencer par reproduire le décalage et documenter le comportement attendu.

**Évolution à long terme.** Le projet reste maintenable si les règles de départ et de fraîcheur sont partagées. Ajouter des écrans avec un nouvel index horaire local multiplierait les scénarios contradictoires. Le prochain investissement utile consiste à rendre ces décisions testables indépendamment de Compose. Garder le module actuel tant qu’une séparation supplémentaire n’apporte pas un gain vérifiable de compilation, de réutilisation ou d’isolation.

## 7. Règles proposées pour la maintenance

Propositions à intégrer ultérieurement après validation. Aucun changement de `AGENTS.md`.

- Préférer des valeurs immuables, des fonctions métier pures et des unités explicites. Valider les entrées aux frontières réseau, préférences et navigation. Réserver les assertions aux invariants démontrés.
- Conserver un propriétaire unique par état métier. Stocker l’instant et le fuseau pertinents. Dériver les libellés selon la langue. Réserver remember aux états éphémères et tester la restauration des choix importants.
- Rattacher les tâches au cycle de vie, conserver l’annulation, fermer les ressources et empêcher les réponses périmées d’écraser la sélection. Distinguer indisponibilité, données anciennes, refus et absence de créneau.
- Limiter permissions, stockage et données envoyées. Aucun secret, jeton, lieu précis ou média privé dans les journaux. Maintenir les contrôles d’accès et quotas côté serveur. Séparer les identités de test et de production.
- Accompagner chaque correction d’un test de non-régression adapté. Isoler les changements de dépendances, de comportement et de structure. Vérifier provenance, avis de sécurité, compatibilité et possibilité de retour avant mise à niveau.

### Avant chaque modification

- [ ] Relire les consignes, contrôler branche et état Git, préciser le comportement à préserver.
- [ ] Reproduire le défaut ou fixer les critères d’acceptation, y compris états vides et erreurs.
- [ ] Identifier les données personnelles, les écrans et les deux langues touchés. Choisir le changement minimal et sa validation.

### Avant chaque mise en production

- [ ] Passer les tests JVM des deux variantes, les scénarios du relais et Lint complet. Examiner les nouveaux avertissements.
- [ ] Exécuter les tests instrumentés et vérifier le parcours sur appareil, dont mise à niveau, démarrage hors ligne, rotation, arrière-plan, refus de permission, carte, export et partage. Vérifier FR/EN et changements d’heure.
- [ ] Contrôler le bundle signé, code de version croissant, certificat attendu, manifeste final, absence de configuration Debug, App Check et quotas réellement déployés.
- [ ] Revoir les dépendances résolues, les déclarations de confidentialité et les exigences Play applicables. Confirmer les retours du test fermé, le suivi des incidents et la procédure de suspension du déploiement.

La section suivante consigne les travaux autorisés après cet audit.
