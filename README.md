# Projet Achat / Vente / Stock

Projet realise dans `projet/` en miroir de la structure du projet `GestionRH-kenny` (Spring Boot + Angular + PrimeNG + PostgreSQL, sessions + CSRF).

## Structure
- `backend/` : API Spring Boot (Java 21, Spring Boot 4.1.2, session cookie + CSRF)
- `frontend/` : application Angular 21 / PrimeNG / Aura
- `datas/db/schema.sql` : schema PostgreSQL + donnees de reference (a executer par toi)

## Base de donnees (a faire par toi)
Le fichier SQL est fourni, l'agent ne l'execute pas.

```bash
createdb achat
psql -d achat -f projet/datas/db/schema.sql
```

Config par defaut (`backend/src/main/resources/application.properties`) :
- `jdbc:postgresql://localhost:5432/achat`
- user/password `postgres` / `postgres`
- timezone `Indian/Antananarivo`

> Ajouter ensuite au moins un utilisateur dans `users` + `user_roles` (roles seedes : ADMIN, DEMANDEUR, ACHETEUR, RESPONSABLE, FINANCE, DIRECTION, MAGASINIER, RECEPTIONNEUR, VENDEUR, INVENTORISTE).

## Lancer
Backend :
```bash
cd projet/backend
./mvnw spring-boot:run
```

Frontend :
```bash
cd projet/frontend
npm install
npm start
```
Proxy `/api` -> `http://localhost:8080` (`frontend/proxy.conf.json`).

## Fonctionnalites implementees
### Achats
- Demande d'achat : creation brouillon (lignes/articles), soumission, detail, liste.
- Validation hierarchique cumulative N1->N2->N3 (paliers `niveaux_validation`, parametre `VALIDATION_DA_CUMULATIVE`), controle createur != approbateur, refus avec motif, historique/audit.
- Proformas : saisie par demande, comparatif, controle min. 3 fournisseurs distincts avant generation BC.
- Choix fournisseur / confirmation budget (endpoints + UI sur la DA).
- Bon de commande : generation depuis proforma retenue (DA approuvee + budget confirme + choix DG), detail, suivi lignes.
- Reception / BR : creation reception, validation idempotente (`stock_applique`) => mise a jour stock disponible/quarantaine + mouvements de stock + statut BC (partiel/recu). Controle surplus.
- Facture fournisseur : saisie lignes, rapprochement 3 pieces (qte acceptee / prix BC, tolerances) => blocage avec motif; paiement (partiel/total, plafond reste a payer).

### Stock / inventaire
- Consultation stock disponible/quarantaine.
- Mouvements de stock (API) + transfert/liberation quarantaine.
- Inventaire : creation brouillon, saisie comptage, validation => ajustements de stock + mouvements tracés.

### Ventes
- Clients, devis (creation/envoi/acceptation), commande client depuis devis accepte.
- Reservation stock, livraison (sortie stock tracée), facture client, encaissement.

### Transversal / admin
- Authentification session + CSRF, roles.
- Parametres systeme (API + ecran), utilisateurs/roles (lecture/admin), journal d'audit (ecran).
- Notifications (API).

## Hypotheses metier appliquees
- Le comparatif fournisseurs exprime les ecarts face au meilleur prix, au delai de livraison le plus court et au delai de paiement le plus long. Les tolerances SEUIL_COMPARAISON_* determinent si deux offres sont considerees equivalentes; elles valent zero par defaut.
- Le choix fournisseur suit DEMANDEUR, RECEPTIONNEUR, FINANCE puis DIRECTION. Chaque etape doit retenir une offre et laisser un commentaire; DIRECTION fait le choix final. Le minimum de fournisseurs (MIN_PROFORMAS) vaut 3 et ne peut pas etre configure en dessous.
- Une facture est exigible a sa date de facture plus le delai de paiement du BC. La part correspondant a un surplus autorise est payable apres un second delai equivalent. Les paiements standard et surplus sont suivis separement.
- Une reclamation qualite est liee a une ligne de BC acceptee. L'envoi email est optionnel et reste en attente si SMTP n'est pas configure.
- Un BC doit etre approuve par une personne differente de son createur avant reception. Un avenant cree une nouvelle version en attente d'approbation et ne reecrit pas l'original.

### Email fournisseur (optionnel)
Pour activer l'envoi des reclamations, configurer les proprietes Spring Mail (SPRING_MAIL_HOST, SPRING_MAIL_PORT, SPRING_MAIL_USERNAME, SPRING_MAIL_PASSWORD), puis definir ACHAT_MAIL_ENABLED=true et ACHAT_MAIL_FROM. Sans SMTP ou adresse email fournisseur, la reclamation est enregistree et signalee en attente d'envoi.

## Notes
- La base n'est pas executee par l'agent (contrainte demandee) : utiliser `datas/db/schema.sql`.
- Le controle de build execute : `./mvnw -q -DskipTests compile` (backend OK). Build frontend non execute ici (dependances npm non installees).
