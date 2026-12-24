# Bike Weather 0.1.31 — relais HeiGIT privé

> Historique 0.1.31 uniquement. Pour la 0.1.32 B, suivre le [guide de développement](../dev/README.md).

Déployer uniquement sur le Worker de test. Conserver les secrets de production HEIGIT_API_KEY et TEST_TOKEN (32 caractères ou plus, distincts). Ne jamais les inclure dans Git ou l’APK. Désactiver les journaux de requêtes et les traces pour ces essais. Dans Edit code → Latest, remplacer tout worker.js, déployer et ouvrir l’URL principale en HTTPS hors de la prévisualisation. Aucun abonnement ni stockage supplémentaire requis pour ce test.

## Recette

1. Vérifier le code avec un code erroné (401), puis avec TEST_TOKEN (200). Aucun appel fournisseur.
2. Chercher Place de la République, Paris puis Place de la Bastille, Paris. Sélectionner les lieux exacts avant de calculer. Relever les temps, la distance et le nombre de points.
3. Refaire avec Quai des Belges, Marseille et Place Castellane, Marseille. Six appels au total pour deux essais sans nouvelle recherche. Vérifier les quotas dans HeiGIT.
4. Modifier le départ. Le calcul doit rester désactivé jusqu’à la nouvelle recherche. Les valeurs des temps sont indicatives. La durée du fournisseur diffère de celle calculée à la vitesse du cycliste dans Bike Weather.
5. Pour fermer le test, supprimer TEST_TOKEN et déployer. Vérifier que la racine répond 503. Pour revenir à la V2, redéployer son code avec les secrets en place.

## Contrat

POST HTTPS avec Authorization Bearer TEST_TOKEN et Content-Type application/json, sans paramètres dans l’URL. Corps de 2 048 octets maximum avec Content-Length. GET / sert le formulaire privé dont l’accès aux données nécessite le code.

- /v1/check avec {} vérifie la configuration locale uniquement.
- /v1/search avec {"text":"Place Castellane, Marseille"} renvoie jusqu’à six points GeoJSON avec properties.label. De 3 à 160 caractères. Une liste vide signifie aucun résultat.
- /v1/route avec {"coordinates":[[2.3631,48.8674],[2.3692,48.8532]]} renvoie la première LineString complète et properties.summary.distance en mètres et duration en secondes. Deux points distincts en longitude puis latitude, profil cycling-regular.
- Réponses JSON. 401 code refusé, 403 origine étrangère, 400 saisie invalide, 422 calcul ou recherche impossible, 429 limite locale ou fournisseur, 502 erreur fournisseur, 503 configuration absente, 504 délai dépassé. Aucun nouvel essai automatique.

## Limites avant publication

Le Worker ne journalise rien explicitement. Les adresses sont envoyées à HeiGIT dans la requête Pelias et les coordonnées dans le corps du calcul. Les politiques des prestataires restent à vérifier. Utiliser des lieux publics. Limite glissante par instance de 10 recherches et 5 trajets par minute après authentification. Une nouvelle instance repart à zéro. Les bindings Rate Limiting optionnels SEARCH_LIMIT et ROUTE_LIMIT ajoutent une limite par centre de données. Aucun plafond mondial garanti. Avant ouverture publique, prévoir une protection contre les abus adaptée au client Android et aux quotas globaux, remplacer le code partagé et retirer le formulaire. Le secret de test reste réservé au navigateur.

Tests locaux avec Node 24 depuis ce dossier, commande `node test.mjs`. Toutes les réponses réseau sont simulées.
