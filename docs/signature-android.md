# Bike Weather · Du dépôt Windows à Google Play

La 0.1.37 (43) a été validée sur la piste interne. L’exemple suivant cible la **0.1.38 (44)**, validée sur téléphone en V13. Vérifier la disponibilité du commit approuvé sur `develop` avant la signature. Adapter les numéros aux versions suivantes.

## 1. Retrouver la bonne version sous PowerShell

```powershell
Set-Location -LiteralPath "$HOME\AndroidStudioProjects\weather-bike" -ErrorAction Stop
git status --short --branch
git remote -v
```

Vérifier le dépôt et les modifications locales. Si des travaux sont en cours, les préserver avant toute mise à jour. Pour récupérer la version approuvée depuis GitHub sur une copie propre, exécuter les commandes suivantes. En cas d’erreur, s’arrêter.

```powershell
git switch develop
git pull --ff-only origin develop
git log -1 --oneline
Select-String -Path .\build.gradle -Pattern '^\s*(applicationId |versionCode |versionName )'
```

Comparer le dernier commit avec celui validé. Vérifier `fr.bikeweather`, `versionName '0.1.38'` et `versionCode 44`. Si le code affiché est encore 43, ne pas signer. Le script compile les fichiers présents sur le PC. Une fusion sur `main` est inutile pour le test interne.

## 2. Contrôler et signer

```powershell
Test-Path -LiteralPath "D:\BikeWeather-Security\bikeweather-upload.jks"
Test-Path -LiteralPath ".\src\release\google-services.json"
Test-Path -LiteralPath ".\src\debug\google-services.json"
.\signer-aab.cmd --check
if ($LASTEXITCODE -ne 0) { throw "Échec du contrôle de signature" }
```

Les trois chemins doivent renvoyer `True`. Le mode `--check` vérifie les prérequis et le démarrage de Gradle. Le mot de passe sera vérifié lors de la signature.

```powershell
.\signer-aab.cmd
if ($LASTEXITCODE -ne 0) { throw "Signature interrompue" }
$aab = Get-Item -LiteralPath ".\build\outputs\bundle\release\BikeWeather-release.aab" -ErrorAction Stop
$aab | Select-Object FullName, LastWriteTime, Length
Set-Clipboard -Value $aab.FullName
```

Saisir le mot de passe à l’invite masquée. Attendre `BUILD SUCCESSFUL`, `jar verified.` et `AAB signe`. Vérifier le chemin, la date et l’empreinte du certificat d’envoi dans **App integrity → App signing**. Le chemin complet du fichier est copié dans le presse-papiers pour la boîte de dialogue d’import. En cas d’échec, un ancien AAB peut encore être présent.

## 3. Créer la release de test interne

1. Ouvrir [Google Play Console](https://play.google.com/console/), sélectionner **Bike Weather** et vérifier le package `fr.bikeweather`.
2. Aller dans **Test and release → Testing → Internal testing → Releases**. Vérifier la piste avant toute confirmation. Conserver la liste existante dans **Testers** si elle convient.
3. Cliquer sur **Create new release**. Si un brouillon existe pour cette version, reprendre **Edit release**.
4. Dans **App bundles**, choisir **Upload**, coller le chemin avec **Ctrl+V** et ouvrir le fichier. Attendre la fin de l’analyse. Vérifier **44 (0.1.38)**. L’APK ARM64 de Bike Weather Test est réservé aux essais locaux.
5. Conserver le nom proposé ou saisir `0.1.38 (44) – Test interne`. Dans **Release notes**, reprendre les balises de langue proposées par la console. Exemple à adapter après recette.

```text
<fr-FR>
Comparez les départs avec les graphiques de score vélo, pluie, vent et qualité de l’air. Avec votre autorisation, Ma position se met à jour au retour dans l’application. Amélioration de la synchronisation des départs, de la stabilité de la carte et du partage vidéo. Nouvelle option pour oublier le lieu enregistré et navigation horaire améliorée avec TalkBack.
</fr-FR>
<en-US>
Compare departures with Biking Score, rain, wind and air quality charts. With your permission, My location refreshes when you return to the app. Improved start time syncing, map stability and video sharing. You can now forget your saved location and navigate hourly charts more easily with TalkBack.
</en-US>
```

6. Enregistrer si nécessaire, puis choisir **Next** ou **Review release**. Corriger les erreurs bloquantes, examiner les avertissements et relire le résumé.
7. Confirmer **Start rollout to internal testing** ou **Save and publish** selon l’écran. Si la console demande un envoi pour examen, vérifier les changements en attente dans **Publishing overview** avant de les envoyer. Attendre le statut disponible pour les testeurs.
8. Sur le téléphone, utiliser le compte Google inscrit au test interne. Ouvrir le lien de participation depuis **Testers** si nécessaire, puis **Mettre à jour** dans le Play Store. Ouvrir **Bike Weather**, vérifier la version et tester un trajet, la carte et une Story. La Release utilise Play Integrity et le relais PROD.

## 4. Réutiliser la version sur le test fermé

Pour distribuer exactement le même AAB, choisir **Promote release** vers **Closed testing → Alpha** si proposé, ou créer une release sur Alpha et sélectionner le bundle 44 via **Add from library**. Contrôler pays, testeurs, notes et piste avant confirmation. Un testeur interne doit quitter le test interne puis rejoindre le test fermé pour participer à celui-ci.

Si Google indique que le code est déjà utilisé, reprendre le bundle existant pour le même binaire. Si le code source a changé, attribuer un code supérieur inédit, reconstruire et tester. Le déploiement en production reste une décision distincte.

[Aide Google Play sur la préparation et le déploiement des versions](https://support.google.com/googleplay/android-developer/answer/9859348?hl=fr)

## Référence technique et sécurité

Depuis la racine du dépôt, sur develop, conserver les configurations Firebase locales dans src/debug/google-services.json (fr.bikeweather.debug) et src/release/google-services.json (fr.bikeweather). Vérifier que les fichiers restent ignorés avec `git check-ignore src/debug/google-services.json src/release/google-services.json`.

1. Installer Android Studio avec le SDK 36 et un JDK 21 ou 17. Tester avec `.\signer-aab.cmd --check` avant la signature. Si nécessaire, définir BW_JAVA_HOME dans la session PowerShell vers la racine du JDK. Le script fixe JAVA_HOME et org.gradle.java.home pour son exécution uniquement. Vérifier la clé d’envoi dans `D:\BikeWeather-Security\bikeweather-upload.jks` et son alias bikeweather-upload. Le script suppose le même mot de passe pour le magasin et la clé. Garder une sauvegarde chiffrée hors du PC et le mot de passe séparément.
2. Depuis PowerShell, exécuter `.\gradlew.bat testDebugUnitTest testReleaseUnitTest`. Les tests du relais vérifient les URL sans requêtes réelles. Debug utilise App Check Debug et le Worker dev. Release utilise Play Integrity et le Worker prod.
3. Exécuter `.\signer-aab.cmd` dans une copie de confiance. La saisie est masquée et le mot de passe est transmis aux processus de compilation via une variable temporaire. Ne jamais le passer en argument ou le placer dans gradle.properties. Ne pas utiliser le script compact.gradle pour publier.
4. Attendre BUILD SUCCESSFUL et jar verified. Comparer le SHA-256 affiché au certificat d’envoi. En cas de doute, contrôler le magasin en lecture seule avec la commande ci-dessous. Le fichier attendu est `build\outputs\bundle\release\BikeWeather-release.aab`. Une nouvelle génération remplace le bundle local précédent.

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" "-J-Duser.language=en" "-J-Duser.country=US" -list -v -keystore "D:\BikeWeather-Security\bikeweather-upload.jks" -alias "bikeweather-upload"
```

La commande bundleRelease seule ne demande pas la signature d’envoi. Chaque nouveau binaire envoyé à Google Play doit avoir un versionCode inédit et croissant.

Pour Firebase App Check, enregistrer l’empreinte du certificat de signature fourni par Google Play App Signing. Ne pas autoriser de jeton Debug dans le projet de production. Suivre le [guide du relais](../backend/dev/DEPLOIEMENT-PROD.md) avant activation. Vérifier les trajets depuis une installation distribuée sur la piste interne. L’absence de clé HeiGIT sur le Worker provoque un refus de service après obtention du jeton. L’échec d’attestation peut intervenir avant tout appel au Worker.

En cas de perte de la clé, restaurer la sauvegarde. Après inscription à Play App Signing, une réinitialisation de la clé d’envoi peut être demandée dans Play Console. Ne jamais transmettre de fichier de clés ni de mot de passe au support.

## Dépannage Windows

Si Gradle affiche `Unsupported class file major version 69`, vérifier le JDK choisi. Java 25 est incompatible avec Gradle 8.11.1. Le script cherche un JDK 21 ou 17 avant de demander le mot de passe. Si besoin, sélectionner un JDK installé en adaptant ce chemin dans PowerShell.

```powershell
$env:BW_JAVA_HOME = 'C:\chemin\vers\jdk-21'
.\signer-aab.cmd --check
```

Contrôler la ligne « JDK retenu » et le succès de Gradle, puis relancer la signature. Si Android Studio échoue encore, sélectionner le même JDK dans Settings → Build Tools → Gradle → Gradle JDK. En cas de MissingFormatArgumentException dans keytool, conserver les deux paramètres de langue entre guillemets comme ci-dessus. Ces erreurs ne justifient pas de recréer la clé.
