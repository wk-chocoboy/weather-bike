# Bike Weather 0.1.36 · code 42

[Suivi Excel](BikeWeather-0.1.36-UAT.xlsx) · [Signature Windows](signature-android.md) · [Recette précédente](recette-0.1.35.md)

## Correction validée sur téléphone

Après sélection de Paris, la 0.1.35 affichait « Prévisions anciennes » alors que la réponse venait d’arriver. L’heure de comparaison pouvait précéder la réception de plusieurs secondes. La nouvelle lecture de l’heure déclenche le calcul des scores sans attendre la minute suivante ni relancer la requête.

L’utilisateur a confirmé le correctif sur l’APK de test ARM64 portant encore le code 41. Le trajet Tour Eiffel → Louvre a également fonctionné en DEV et en test interne sur la 0.1.35. Ces résultats servent de référence pour le code 42.

## Contrôles du code 42

- 84 tests Debug et 81 Release réussis. Le test de fraîcheur simule une réponse 37 secondes après le dernier relevé et vérifie la limite entre 1 799 et 1 800 secondes. Il teste la règle de calcul. Le changement de lieu dans l’interface se vérifie sur téléphone.
- Lint de publication et validation du bundle par bundletool réussis. Le bundle Release cible Android 16 (API 36), minimum 26. La signature d’envoi reste à effectuer sous Windows.

## Recette sur la piste interne après signature

1. Installer le code 42 via Google Play et vérifier la conservation des préférences.
2. En milieu de minute, changer de ville de Paris à Marseille puis Londres. Dès la réception, vérifier l’heure locale, la météo et les scores dans Aujourd’hui et dans la comparaison des départs, sans actualisation manuelle.
3. Refaire le contrôle en anglais et avec la position approximative. Un cache réellement périmé doit toujours déclencher l’avertissement.
4. Calculer Tour Eiffel → Louvre sur le relais PROD. Vérifier la carte et les prévisions. Les options de diagnostic Debug doivent rester absentes.
5. Avant diffusion publique, revoir les déclarations Health et Data safety ainsi que la version affichée dans la politique de confidentialité.
