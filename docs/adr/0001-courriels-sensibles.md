# 0001 · Protéger les liens en attente de distribution

Décision validée pour C1.

## Contrainte

Le distributeur SMTP doit pouvoir reprendre un envoi après un arrêt du serveur. Le lien ne doit être lisible ni dans la file persistante, ni dans l'audit. Le seul condensat ne suffirait pas à reconstruire le lien à expédier.

## Décision

Conserver le condensat SHA-256 du jeton dans account_token. Chiffrer avant mise en file le corps qui contient le lien avec AES-GCM du JDK, un nonce aléatoire par message et une clé dédiée de 32 octets fournie par l'environnement. Interdire le démarrage avec une clé vide ou invalide. Effacer l'enveloppe après envoi, révocation ou expiration. Garder le secret du titulaire hors de ce flux.

## Conséquences

La base seule ne permet pas de distribuer les courriels en attente. Les instances partagent la même clé jusqu'à traitement de la file. Sa perte impose la révocation des liens affectés et une nouvelle émission autorisée. Voir le [guide d'exploitation](../RUNBOOK.md) et les tests de MailKeyTest, MailDispatcherIT et PasswordLifecycleIT dans la [recette](../lot-0/RECETTE.md).
