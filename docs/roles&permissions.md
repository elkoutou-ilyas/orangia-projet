# Rôles et permissions ORANGIA

Cette matrice résume les permissions déclarées dans `security/RoleAccess.java` et les règles des quatre spécifications de rôle. Les contrôles de service restent nécessaires même si une action est masquée dans l'interface.

| Domaine | Administrateur | Responsable de ferme | RH | Comptable |
|---|---|---|---|---|
| Comptes, rôles, paramètres | Gérer | — | — | — |
| Fermes/parcelles | Gérer | Consulter sa ferme | Consulter | Consulter |
| Ouvriers, affectations, tarifs | Consulter (supervision) | Consulter les ouvriers affectés à sa ferme dans les flux concernés | Gérer | — |
| Présences | Consulter | Saisir et transmettre pour sa ferme | Traiter/valider | — |
| Corrections | Consulter | Demander pour sa ferme | Traiter | — |
| Salaires et paiements de salaire | Consulter | — | Gérer | Consulter les agrégats autorisés |
| Récoltes et stock | Consulter | Gérer récoltes; stock de sa ferme | — | Consulter toutes fermes |
| Clients et expéditions | Consulter | Gérer opérations, sans informations financières | — | Gérer les données financières et confirmer |
| Paiements clients | Consulter | — | — | Gérer |
| Dépenses | Consulter | Demander une dépense | — | Valider demandes et gérer les dépenses réelles |
| Documents | Consulter | Gérer documents opérationnels de sa ferme | Gérer documents RH | Gérer documents financiers |
| Rapports | Consulter | Opérationnels de sa ferme | RH | Financiers et agrégats autorisés |
| Sauvegardes / audit | Gérer sauvegardes et consulter audit | — | — | — |

## Règles transverses

- Les quatre rôles sont `ADMINISTRATEUR`, `RESPONSABLE`, `RH`, `COMPTABLE`.
- Un Responsable est rattaché à une ferme; les services concernés tirent le périmètre de l'utilisateur authentifié. Aucun accès financier aux expéditions ne lui est accordé.
- RH travaille à l'échelle du personnel et des fermes pour présences et paie; il ne gère pas les opérations commerciales.
- Le Comptable confirme les expéditions et traite facturation/paiements; le calcul des salaires reste du ressort de RH, le Comptable ne voit que les agrégats prévus.
- L'Administrateur supervise; les opérations RH et financières listées dans `RoleAccess` sont en consultation seule pour lui.
- Les services vérifient le rôle, le statut actif et, selon l'opération, la ferme, l'état métier et les limites financières.

Les spécifications officielles sont [Admin](descreption-de-project/espc%20admin.pdf), [Responsable](descreption-de-project/espc%20responsable.pdf), [RH](descreption-de-project/espc%20RH.pdf) et [Comptable](descreption-de-project/espc%20contable.pdf). La disponibilité des écrans et le niveau de vérification sont détaillés dans le [guide utilisateur](guide-utilisateur.md) et l'[audit final](audit-livraison.md).
