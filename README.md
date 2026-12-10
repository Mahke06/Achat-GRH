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
- Validation hierarchique cumulative N1->N2->N3 (paliers `niveaux_validation`, parametre `APPROBATION_CUMULATIVE`), controle createur != approbateur, refus avec motif, historique/audit.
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

## Notes
- La base n'est pas executee par l'agent (contrainte demandee) : utiliser `datas/db/schema.sql`.
- Le controle de build execute : `./mvnw -q -DskipTests compile` (backend OK). Build frontend non execute ici (dependances npm non installees).
