# Bike Weather 0.1.33 · Générer le bundle signé sous Windows

Depuis la racine du dépôt, sur develop, conserver les configurations Firebase locales dans src/debug/google-services.json (fr.bikeweather.debug) et src/release/google-services.json (fr.bikeweather). Vérifier que les fichiers restent ignorés avec `git check-ignore src/debug/google-services.json src/release/google-services.json`.

1. Installer Android Studio avec le SDK 35 et un JDK 21 ou 17. Tester avec `.\signer-aab.cmd --check` avant la signature. Si nécessaire, définir BW_JAVA_HOME dans la session PowerShell vers la racine du JDK. Le script fixe JAVA_HOME et org.gradle.java.home pour son exécution uniquement. Vérifier la clé d’envoi dans `D:\BikeWeather-Security\bikeweather-upload.jks` et son alias bikeweather-upload. Le script suppose le même mot de passe pour le magasin et la clé. Garder une sauvegarde chiffrée hors du PC et le mot de passe séparément.
2. Depuis PowerShell, exécuter `.\gradlew.bat testDebugUnitTest testReleaseUnitTest`. Les tests du relais vérifient les URL sans requêtes réelles. Debug utilise App Check Debug et le Worker dev. Release utilise Play Integrity et le Worker prod.
3. Exécuter `.\signer-aab.cmd` dans une copie de confiance. La saisie est masquée et le mot de passe est transmis aux processus de compilation via une variable temporaire. Ne jamais le passer en argument ou le placer dans gradle.properties. Ne pas utiliser le script compact.gradle pour publier.
4. Attendre BUILD SUCCESSFUL et jar verified. Comparer le SHA-256 affiché au certificat d’envoi. En cas de doute, contrôler le magasin en lecture seule avec la commande ci-dessous. Le fichier attendu est `build\outputs\bundle\release\BikeWeather-release.aab`. Une nouvelle génération remplace le bundle local précédent.

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" "-J-Duser.language=en" "-J-Duser.country=US" -list -v -keystore "D:\BikeWeather-Security\bikeweather-upload.jks" -alias "bikeweather-upload"
```

La commande bundleRelease seule ne demande pas la signature d’envoi. Conserver le code 39 uniquement si ce code n’a jamais été envoyé à Google Play. Incrémenter versionCode pour chaque nouvel envoi.

Pour Firebase App Check, enregistrer l’empreinte du certificat de signature fourni par Google Play App Signing. Ne pas autoriser de jeton Debug dans le projet de production. Suivre le [guide du relais](../backend/dev/DEPLOIEMENT-PROD.md) avant activation. Vérifier les trajets depuis une installation distribuée sur la piste interne. L’absence de clé HeiGIT sur le Worker provoque un refus de service après obtention du jeton. L’échec d’attestation peut intervenir avant tout appel au Worker.

En cas de perte de la clé, restaurer la sauvegarde. Après inscription à Play App Signing, une réinitialisation de la clé d’envoi peut être demandée dans Play Console. Ne jamais transmettre de fichier de clés ni de mot de passe au support.

## Dépannage Windows

Si Gradle affiche `Unsupported class file major version 69`, vérifier le JDK choisi. Java 25 est incompatible avec Gradle 8.11.1. Le script cherche un JDK 21 ou 17 avant de demander le mot de passe. Si besoin, sélectionner un JDK installé en adaptant ce chemin dans PowerShell.

```powershell
$env:BW_JAVA_HOME = 'C:\chemin\vers\jdk-21'
.\signer-aab.cmd --check
```

Contrôler la ligne « JDK retenu » et le succès de Gradle, puis relancer la signature. Si Android Studio échoue encore, sélectionner le même JDK dans Settings → Build Tools → Gradle → Gradle JDK. En cas de MissingFormatArgumentException dans keytool, conserver les deux paramètres de langue entre guillemets comme ci-dessus. Ces erreurs ne justifient pas de recréer la clé.
