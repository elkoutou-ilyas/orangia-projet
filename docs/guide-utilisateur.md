# Guide utilisateur ORANGIA

Les noms de pages ci-dessous correspondent aux vues et contrôleurs présents dans `src/main/resources/com/orangia/view/` et `src/main/java/com/orangia/controller/`. Aucune capture d'écran n'est incluse : le lancement GUI n'a pas été vérifié.

**État de vérification commun :** les services métier disposent de tests automatisés, mais les parcours graphiques sont **implémentés mais non vérifiés en runtime JavaFX**. Les accès DAO réels restent à vérifier sur une base PostgreSQL jetable.

Les états sont employés ainsi : **AVAILABLE** = code et tests métier présents; **PARTIALLY IMPLEMENTED** = une dépendance fonctionnelle importante reste en attente; **NOT IMPLEMENTED** = aucun écran/flux ne peut être confirmé dans ce dépôt; **NOT RUNTIME VERIFIED** = pas de recette graphique réelle. Les écrans listés ci-dessous sont présents dans les ressources, mais aucun n'est déclaré runtime vérifié.

## Connexion et choix de l'espace

1. L'administrateur provisionné sélectionne l'espace et se connecte avec son identifiant/mot de passe; l'accès admin inclut le code d'accès dédié.
2. RH, Responsable et Comptable se connectent avec un rôle cohérent avec l'espace choisi.
3. Un compte inactif, un mauvais rôle/espace ou des identifiants non valides sont refusés; les tentatives sont protégées et journalisées.

**Écran :** vues `auth/WelcomeView.fxml`, `auth/WorkspaceSelectionView.fxml`, `auth/LoginView.fxml`, `auth/AdminLoginView.fxml`. Aucun identifiant de connexion n'est documenté ici; obtenir les comptes de démonstration via une procédure sûre du propriétaire du projet. Ne pas utiliser les identifiants intégrés aux scripts de démonstration 006–009 sur une base réelle.

## Administrateur

| Workflow | Écran et étapes réelles prévues | Validations / permissions | État |
|---|---|---|---|
| Comptes | `admin/utilisateurs.fxml` : consulter, rechercher, créer ou mettre à jour des comptes et leur rôle/ferme selon les actions disponibles. | Service utilisateur, rôle Administrateur, statut; un seul compte Administrateur est contraint par le schéma. | **AVAILABLE; NOT RUNTIME VERIFIED** — services/tests d'accès. |
| Fermes/parcelles | `admin/fermes.fxml`, `admin/parcelles.fxml` : consulter et gérer les référentiels. | Contrôles de champs et contraintes de base; accès admin. | **AVAILABLE; NOT RUNTIME VERIFIED** — intégration PostgreSQL ignorée. |
| Audit | `admin/audit.fxml` : rechercher et consulter l'historique. | Consultation autorisée à l'Administrateur; journaux append-only côté DAO. | **AVAILABLE; NOT RUNTIME VERIFIED** — services/tests. |
| Paramètres | `admin/parametres.fxml` : consulter/mettre à jour les paramètres exposés. | Valeurs validées dans le service; les heures et le paramètre de sauvegarde influencent les traitements. | **AVAILABLE; NOT RUNTIME VERIFIED** — tests service. |
| Sauvegarde | `admin/sauvegardes.fxml` : lancer une sauvegarde manuelle, consulter son état; choisir un backup et confirmer avant restauration. | Administrateur seulement; fichier vérifié; restauration refusée vers `orangia` et `orangia_test`; vérifier cible/dossier avant lancement. | **AVAILABLE; NOT RUNTIME VERIFIED** — tests avec exécuteur mocké, aucune sauvegarde réelle. |

## Responsable de ferme

| Workflow | Écran et étapes | Validations / permissions | État |
|---|---|---|---|
| Présences | `responsable/presences.fxml` : choisir la date, préparer la fiche, saisir les absences, enregistrer puis transmettre au RH. | Date obligatoire et non future; ouvriers actifs affectés à la ferme/date; fiche verrouillée après transmission. | **AVAILABLE; NOT RUNTIME VERIFIED** — service/tests. |
| Correction | `responsable/corrections.fxml` : choisir une présence, indiquer statut/horaires demandés, motif et description puis soumettre. | Un Responsable affecté à une ferme; demande vérifiée sur la même ferme; statut et horaires validés; une seule demande en attente par présence une fois migration 012 installée. | **PARTIALLY IMPLEMENTED; NOT RUNTIME VERIFIED** — contrainte DB en attente de migration. |
| Récoltes | `responsable/recoltes.fxml` : enregistrer/modifier/annuler selon statut. | Périmètre de ferme et motif si annulation; les récoltes valides alimentent le stock. | **AVAILABLE; NOT RUNTIME VERIFIED** — services/tests. |
| Expéditions | `responsable/expeditions.fxml` : créer les données opérationnelles et transmettre au circuit Comptable. | La confirmation est réservée au Comptable; aucune donnée de prix/paiement ne doit être affichée au Responsable. | **AVAILABLE; NOT RUNTIME VERIFIED** — services/tests de séparation. |
| Dépenses / clients | `responsable/demandes-depenses.fxml`, `responsable/clients.fxml` : soumettre une demande et consulter/gérer les clients opérationnels autorisés. | Le Responsable demande une dépense; il n'enregistre pas la dépense réelle ni un paiement. | **AVAILABLE; NOT RUNTIME VERIFIED** — tests service. |

Le Responsable n'a pas de sélecteur de ferme; tous les flux doivent utiliser la ferme liée à sa session. Il ne consulte pas les données financières d'expédition. Référence : [spécification Responsable](descreption-de-project/espc%20responsable.pdf).

## RH

| Workflow | Écran et étapes | Validations / permissions | État |
|---|---|---|---|
| Personnel et affectations | `rh/ouvriers.fxml`, `rh/affectations.fxml`, `rh/tarifs.fxml` : gérer ouvriers, affectations datées et tarifs. | Unicité du code/CIN et statuts/champs valides; conservation des anciennes affectations. | **AVAILABLE; NOT RUNTIME VERIFIED** — tests service; GUI/PG non vérifiés. |
| Validation présence | `rh/presences.fxml` : consulter les fiches transmises, valider ou retourner suivant les actions exposées. | RH traite les fiches; une fiche transmise est verrouillée pour Responsable. | **AVAILABLE; NOT RUNTIME VERIFIED** — workflow service testé. |
| Corrections | `rh/corrections.fxml` : examiner la demande, puis accepter ou refuser avec commentaire si fourni. | Demande en attente; état initial de la présence contrôlé avant application; rôle RH requis. | **PARTIALLY IMPLEMENTED; NOT RUNTIME VERIFIED** — tests service; index unique à appliquer pour course PostgreSQL. |
| Salaires et paiements | `rh/salaires.fxml`, `rh/paiements-salaires.fxml` : calculer/générer les salaires et enregistrer un paiement. | Période, présence validée, tarif applicable et montant restant contrôlés par les services. | **AVAILABLE; NOT RUNTIME VERIFIED** — tests RH/salaire; PostgreSQL et écran non vérifiés. |
| Rapports | `rh/rapports-rh.fxml` : produire/consulter les rapports disponibles. | Données RH uniquement selon rôle. | **AVAILABLE; NOT RUNTIME VERIFIED** — tests de service; export non vérifié. |

RH travaille sur le périmètre global du personnel et ne gère pas les expéditions/paiements commerciaux. Référence : [spécification RH](descreption-de-project/espc%20RH.pdf).

## Comptable

| Workflow | Écran | Règles de service | État |
|---|---|---|---|
| Expéditions à traiter | `comptable/expeditions.fxml` | Confirmer/refuser selon état; le stock ne baisse qu'après confirmation; les opérations de prix restent Comptable. | **AVAILABLE; NOT RUNTIME VERIFIED** — 25 tests ExpeditionService sans échec; GUI/PG non vérifiés. |
| Tarifs/facturation | Pages comptables des expéditions et rapports | Calcul de montant selon tarifs associés à l'expédition; Responsable ne lit pas les prix. | **AVAILABLE; NOT RUNTIME VERIFIED** — tests facturation/service. |
| Paiements | `comptable/paiements.fxml` | Paiements partiels possibles, cumul plafonné au montant dû, remboursements conservés comme opérations distinctes. | **AVAILABLE; NOT RUNTIME VERIFIED** — tests service, DAO PG non vérifié. |
| Dépenses | `comptable/depenses.fxml`, `comptable/demande-depense.fxml` | Traiter les demandes et saisir la dépense réelle après réalisation; accepter une demande ne crée pas automatiquement une dépense. | **AVAILABLE; NOT RUNTIME VERIFIED** — tests service. |
| Rapports | `comptable/rapports.fxml` | Rapports financiers et consultation agrégée RH autorisée; pas de modification des salaires. | **AVAILABLE; NOT RUNTIME VERIFIED** — tests d'accès/rapport. |

Référence : [spécification Comptable](descreption-de-project/espc%20contable.pdf).

## Erreurs et support

En cas de refus, conserver le message, le rôle et l'action tentée; ne pas copier de mots de passe ni de données personnelles dans les journaux de support. Pour un problème de connexion, vérifier le host, le port 5432, le nom exact de base et la configuration locale. Pour un problème de sauvegarde, vérifier d'abord la cible JDBC et le répertoire configuré; ne pas lancer une restauration expérimentale.
