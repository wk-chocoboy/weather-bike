# Cycliste de l'écran Aujourd'hui

Depuis la racine, exécuter `python -B tools/ride/generer.py` avec Python 3.11 et svgpathtools 1.8.0. Les 41 fichiers sous src/main/assets/ride sont des tableaux de calques Lottie. Les livrer ensemble. Le SVG et le générateur restent hors de l'APK.

RideScene.kt choisit quatre fragments selon Hour et Advice.wear. Les deux premiers contiennent les vêtements avec la cycliste et le vélo. Les deux autres contiennent les effets puis le ciel. Le premier chiffre des fichiers fx et sky correspond au niveau de vent. Le second décrit l'intensité de la pluie pour fx ou le ciel pour sky. Les seuils de sélection sont dans Hour.scene. Les valeurs du générateur servent à dessiner chaque classe. Le vent est symbolique, sans estimation du cap du vélo.

La lecture se fait via Lottie Android sur deux secondes. Les accessoires fins, la neige et la nuit ne disposent pas de dessins dédiés. En l'absence de tenue calculable ou en cas d'erreur de chargement, l'illustration fixe reste disponible.

Lors d’un changement de scène, `rememberRideDrawable` garde la dernière animation en mouvement pendant le chargement. Seule la requête la plus récente peut remplacer le dessin. L’écran conserve les trois derniers dessins pour les allers-retours. Les autres scènes utilisent le cache de compositions de Lottie. Conserver la même horloge de pédalage et éviter de recréer l’état avec `key(scene)`, qui réafficherait l’image fixe à chaque changement.

Tests locaux avec `./gradlew testDebugUnitTest assembleDebug`. Test réseau facultatif avec `./gradlew -PliveApis testDebugUnitTest --tests '*LiveRideTest'`. Sur appareil, vérifier le changement rapide de créneau, la modification de l'effort, la reprise après mise en arrière-plan et la fluidité sous forte pluie. Balayer les heures dans les deux sens en observant la veste, les nuages et les pédales. Le test Android `RideTransitionTest` simule deux changements rapides et une réponse tardive.
