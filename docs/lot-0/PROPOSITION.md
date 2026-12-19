# Lot 0 · Proposition de revue de C0 et C1

Brouillon local de description. Aucune demande de fusion ouverte.

## Changements proposés

Le socle de vérification protège les évolutions Java, React et OpenAPI. L'invitation remplace le choix du mot de passe par un tiers. Les cinq profils peuvent changer leur mot de passe. Le parcours de récupération envoie un lien à durée limitée et le renvoi est restreint à la filière ou à l'entreprise autorisée.

## Points à examiner avant intégration

1. Examiner le [périmètre et les transitions](../specs/invitation.md) ainsi que la [protection des liens](../adr/0001-courriels-sensibles.md).
2. Configurer STAGEENSA_MAIL_KEY et vérifier la restauration d'une sauvegarde V2 avant d'appliquer V3 hors environnement jetable. Préparer le déploiement coordonné du client et du serveur pour les [deux retraits de champ](OASDIFF.md).
3. Consulter les [captures de comparaison](VISUEL.html) et la [recette](RECETTE.md). Les suites locales passent. Les deux quotas de JaCoCo sont respectés. La CI distante et les contrôles de fin de lot restent ouverts.
4. Attendre C2 et C3 et leurs contrôles avant clôture du lot. Les choix F1.5, D09 et D11 restent réservés à l'encadrant.
