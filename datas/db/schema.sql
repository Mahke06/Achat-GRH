-- Schema Achat / Vente / Stock (PostgreSQL)
-- A implementer/adapter par l'etudiant (contraintes, indexes, seed selon besoin).

BEGIN;

SET TIME ZONE 'Indian/Antananarivo';

-- =========================
-- REFERENTIELS / SECURITE
-- =========================
CREATE TABLE IF NOT EXISTS roles (
    id SERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    libelle VARCHAR(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS statuts_validation_compte (
    id SERIAL PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    libelle VARCHAR(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS users (
    id SERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(254) NOT NULL UNIQUE,
    full_name VARCHAR(150),
    password_hash VARCHAR(255) NOT NULL,
    administrative_validation_status_id INTEGER NOT NULL REFERENCES statuts_validation_compte(id),
    is_suspended BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS user_roles (
    user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id INTEGER NOT NULL REFERENCES roles(id) ON DELETE RESTRICT,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE IF NOT EXISTS departements (
    id SERIAL PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    nom VARCHAR(150) NOT NULL UNIQUE,
    actif BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS employes (
    id SERIAL PRIMARY KEY,
    user_id INTEGER NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    departement_id INTEGER REFERENCES departements(id),
    poste VARCHAR(120),
    actif BOOLEAN NOT NULL DEFAULT TRUE
);

-- =========================
-- PARAMETRAGE
-- =========================
CREATE TABLE IF NOT EXISTS parametres_systeme (
    id SERIAL PRIMARY KEY,
    cle VARCHAR(80) NOT NULL UNIQUE,
    valeur TEXT NOT NULL,
    description TEXT,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Seuils de validation DA par montant (cumulatifs N1->N2->N3...)
CREATE TABLE IF NOT EXISTS niveaux_validation (
    id SERIAL PRIMARY KEY,
    code VARCHAR(20) NOT NULL UNIQUE,          -- N1, N2, N3
    libelle VARCHAR(100) NOT NULL,
    montant_min NUMERIC(18,2) NOT NULL DEFAULT 0,
    montant_max NUMERIC(18,2),                  -- NULL = infini
    role_code VARCHAR(40) NOT NULL,             -- role requis pour valider
    ordre SMALLINT NOT NULL,
    actif BOOLEAN NOT NULL DEFAULT TRUE
);

-- =========================
-- REFERENTIELS METIER
-- =========================
CREATE TABLE IF NOT EXISTS fournisseurs (
    id SERIAL PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    nom VARCHAR(150) NOT NULL,
    email VARCHAR(254),
    telephone VARCHAR(40),
    adresse TEXT,
    conditions_paiement_defaut VARCHAR(150),
    actif BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS articles (
    id SERIAL PRIMARY KEY,
    sku VARCHAR(60) NOT NULL UNIQUE,
    libelle VARCHAR(200) NOT NULL,
    unite VARCHAR(30) NOT NULL DEFAULT 'UNITE',
    est_matiere_premiere BOOLEAN NOT NULL DEFAULT FALSE,
    surplus_reception_autorise BOOLEAN NOT NULL DEFAULT FALSE,
    stock_disponible NUMERIC(18,3) NOT NULL DEFAULT 0,
    stock_quarantaine NUMERIC(18,3) NOT NULL DEFAULT 0,
    seuil_alerte NUMERIC(18,3) NOT NULL DEFAULT 0,
    actif BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_articles_stock_non_negatif CHECK (stock_disponible >= 0 AND stock_quarantaine >= 0)
);

-- =========================
-- DEMANDE D'ACHAT
-- =========================
CREATE TABLE IF NOT EXISTS statuts_demande_achat (
    id SERIAL PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    libelle VARCHAR(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS demandes_achat (
    id SERIAL PRIMARY KEY,
    numero VARCHAR(40) NOT NULL UNIQUE,
    demandeur_id INTEGER NOT NULL REFERENCES users(id),
    departement_id INTEGER REFERENCES departements(id),
    date_souhaitee DATE,
    centre_cout VARCHAR(100),
    justification TEXT NOT NULL,
    priorite VARCHAR(30) NOT NULL DEFAULT 'NORMALE', -- URGENTE/NORMALE/BASSE
    type_besoin VARCHAR(30) NOT NULL DEFAULT 'HORS_MP', -- MP / HORS_MP
    statut_id INTEGER NOT NULL REFERENCES statuts_demande_achat(id),
    fournisseur_retenu_id INTEGER REFERENCES fournisseurs(id),
    montant_estime NUMERIC(18,2) NOT NULL DEFAULT 0,
    budget_confirme BOOLEAN NOT NULL DEFAULT FALSE,
    budget_confirme_par INTEGER REFERENCES users(id),
    budget_confirme_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    submitted_at TIMESTAMPTZ
);

ALTER TABLE articles ADD COLUMN IF NOT EXISTS seuil_alerte NUMERIC(18,3) NOT NULL DEFAULT 0;
ALTER TABLE demandes_achat ADD COLUMN IF NOT EXISTS fournisseur_retenu_id INTEGER REFERENCES fournisseurs(id);

CREATE TABLE IF NOT EXISTS lignes_demande_achat (
    id SERIAL PRIMARY KEY,
    demande_achat_id INTEGER NOT NULL REFERENCES demandes_achat(id) ON DELETE CASCADE,
    article_id INTEGER NOT NULL REFERENCES articles(id),
    quantite NUMERIC(18,3) NOT NULL CHECK (quantite > 0),
    prix_estime NUMERIC(18,2) NOT NULL DEFAULT 0,
    motif TEXT
);

-- Historique/approbations DA (validation hierarchique, motif, audit)
CREATE TABLE IF NOT EXISTS approbations_demande_achat (
    id SERIAL PRIMARY KEY,
    demande_achat_id INTEGER NOT NULL REFERENCES demandes_achat(id) ON DELETE CASCADE,
    niveau_code VARCHAR(20) NOT NULL,          -- N1/N2/N3/FINANCE/...
    approbateur_id INTEGER NOT NULL REFERENCES users(id),
    decision VARCHAR(20) NOT NULL,              -- APPROUVE / REJETE
    commentaire TEXT,
    decided_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================
-- PROFORMAS / CONSULTATION FOURNISSEURS
-- =========================
CREATE TABLE IF NOT EXISTS proformas_fournisseur (
    id SERIAL PRIMARY KEY,
    demande_achat_id INTEGER NOT NULL REFERENCES demandes_achat(id) ON DELETE CASCADE,
    fournisseur_id INTEGER NOT NULL REFERENCES fournisseurs(id),
    reference_proforma VARCHAR(80),
    numero_proforma VARCHAR(80),
    date_proforma DATE NOT NULL DEFAULT CURRENT_DATE,
    delai_livraison_jours INTEGER NOT NULL DEFAULT 0 CHECK (delai_livraison_jours >= 0),
    delai_paiement_jours INTEGER NOT NULL DEFAULT 0 CHECK (delai_paiement_jours >= 0),
    conditions TEXT,
    note_qualite TEXT,
    qualite_note VARCHAR(120),
    montant_total NUMERIC(18,2) NOT NULL DEFAULT 0,
    devise VARCHAR(10) NOT NULL DEFAULT 'MGA',
    statut VARCHAR(20) NOT NULL DEFAULT 'RECUE', -- RECUE / RETENUE / REJETEE
    choisie BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS lignes_proforma (
    id SERIAL PRIMARY KEY,
    proforma_id INTEGER NOT NULL REFERENCES proformas_fournisseur(id) ON DELETE CASCADE,
    ligne_demande_achat_id INTEGER REFERENCES lignes_demande_achat(id),
    article_id INTEGER NOT NULL REFERENCES articles(id),
    quantite NUMERIC(18,3) NOT NULL CHECK (quantite > 0),
    prix_unitaire NUMERIC(18,2) NOT NULL CHECK (prix_unitaire >= 0),
    montant_ligne NUMERIC(18,2) NOT NULL DEFAULT 0,
    delai_livraison_jours INTEGER
);

CREATE TABLE IF NOT EXISTS choix_fournisseur_da (
    id SERIAL PRIMARY KEY,
    demande_achat_id INTEGER NOT NULL REFERENCES demandes_achat(id) ON DELETE CASCADE,
    proforma_id INTEGER NOT NULL REFERENCES proformas_fournisseur(id),
    acteur_role VARCHAR(40) NOT NULL,
    acteur_user_id INTEGER REFERENCES users(id),
    decision VARCHAR(20) NOT NULL DEFAULT 'RETENU',
    priorite_appliquee VARCHAR(40),
    commentaire TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS confirmations_budget (
    id SERIAL PRIMARY KEY,
    demande_achat_id INTEGER NOT NULL REFERENCES demandes_achat(id) ON DELETE CASCADE,
    confirme_par INTEGER REFERENCES users(id),
    montant_confirme NUMERIC(18,2),
    commentaire TEXT,
    confirme_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Decisions de choix (demandeur, receptionneur, finance, DG)
CREATE TABLE IF NOT EXISTS decisions_choix_fournisseur (
    id SERIAL PRIMARY KEY,
    demande_achat_id INTEGER NOT NULL REFERENCES demandes_achat(id) ON DELETE CASCADE,
    proforma_id INTEGER REFERENCES proformas_fournisseur(id),
    acteur_role VARCHAR(40) NOT NULL,           -- DEMANDEUR/RECEPTIONNEUR/FINANCE/DG
    decideur_id INTEGER NOT NULL REFERENCES users(id),
    decision VARCHAR(20) NOT NULL,              -- PROPOSE / RETENU / REJETE
    priorite_appliquee VARCHAR(40),             -- URGENCE / MARGE / PAIEMENT / PRIX
    commentaire TEXT,
    decided_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================
-- BON DE COMMANDE
-- =========================
CREATE TABLE IF NOT EXISTS statuts_bon_commande (
    id SERIAL PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    libelle VARCHAR(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS bons_commande (
    id SERIAL PRIMARY KEY,
    numero VARCHAR(40) NOT NULL UNIQUE,
    demande_achat_id INTEGER REFERENCES demandes_achat(id),
    fournisseur_id INTEGER NOT NULL REFERENCES fournisseurs(id),
    proforma_id INTEGER REFERENCES proformas_fournisseur(id),
    statut_id INTEGER NOT NULL REFERENCES statuts_bon_commande(id),
    date_commande DATE NOT NULL DEFAULT CURRENT_DATE,
    date_livraison_prevue DATE,
    delai_livraison_jours INTEGER,
    delai_paiement_jours INTEGER,
    conditions_paiement TEXT,
    lieu_livraison VARCHAR(160),
    taxes NUMERIC(18,2) NOT NULL DEFAULT 0,
    montant_total NUMERIC(18,2) NOT NULL DEFAULT 0,
    version_numero INTEGER NOT NULL DEFAULT 1,
    parent_bon_commande_id INTEGER REFERENCES bons_commande(id), -- avenant/version
    motif_version TEXT,
    created_by INTEGER REFERENCES users(id),
    approved_by INTEGER REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    approved_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS lignes_bon_commande (
    id SERIAL PRIMARY KEY,
    bon_commande_id INTEGER NOT NULL REFERENCES bons_commande(id) ON DELETE CASCADE,
    ligne_demande_achat_id INTEGER REFERENCES lignes_demande_achat(id), -- origine DA
    article_id INTEGER NOT NULL REFERENCES articles(id),
    quantite_commandee NUMERIC(18,3) NOT NULL CHECK (quantite_commandee > 0),
    prix_unitaire NUMERIC(18,2) NOT NULL CHECK (prix_unitaire >= 0),
    taxe NUMERIC(18,2) NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS bons_commande_avenants (
    id SERIAL PRIMARY KEY,
    bon_commande_id INTEGER NOT NULL REFERENCES bons_commande(id) ON DELETE CASCADE,
    numero_avenant VARCHAR(60) NOT NULL,
    motif TEXT,
    nouveau_montant_total NUMERIC(18,2),
    nouvelle_date_livraison DATE,
    cree_par INTEGER REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================
-- RECEPTION / BR / BON RETOUR
-- =========================
CREATE TABLE IF NOT EXISTS receptions (
    id SERIAL PRIMARY KEY,
    numero VARCHAR(40) NOT NULL UNIQUE,
    bon_commande_id INTEGER NOT NULL REFERENCES bons_commande(id),
    fournisseur_id INTEGER NOT NULL REFERENCES fournisseurs(id),
    numero_bl_fournisseur VARCHAR(80),
    date_reception TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    receptionneur_id INTEGER REFERENCES users(id),
    created_by INTEGER REFERENCES users(id),
    statut VARCHAR(20) NOT NULL DEFAULT 'BROUILLON', -- BROUILLON/A_APPROUVER/VALIDE
    commentaire TEXT,
    stock_applique BOOLEAN NOT NULL DEFAULT FALSE,   -- idempotence: augmente stock une seule fois
    validated_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS lignes_reception (
    id SERIAL PRIMARY KEY,
    reception_id INTEGER NOT NULL REFERENCES receptions(id) ON DELETE CASCADE,
    ligne_bon_commande_id INTEGER NOT NULL REFERENCES lignes_bon_commande(id),
    article_id INTEGER NOT NULL REFERENCES articles(id),
    quantite_recue NUMERIC(18,3) NOT NULL DEFAULT 0 CHECK (quantite_recue >= 0),
    quantite_acceptee NUMERIC(18,3) NOT NULL DEFAULT 0 CHECK (quantite_acceptee >= 0),
    quantite_refusee NUMERIC(18,3) NOT NULL DEFAULT 0 CHECK (quantite_refusee >= 0),
    quantite_en_quarantaine NUMERIC(18,3) NOT NULL DEFAULT 0 CHECK (quantite_en_quarantaine >= 0),
    motif_refus TEXT,
    CONSTRAINT ck_reception_coherence CHECK (quantite_acceptee + quantite_refusee <= quantite_recue),
    CONSTRAINT ck_reception_quantites_totales CHECK (quantite_acceptee + quantite_refusee + quantite_en_quarantaine <= quantite_recue)
);

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_reception_quantites_totales') THEN
    ALTER TABLE lignes_reception ADD CONSTRAINT ck_reception_quantites_totales
      CHECK (quantite_acceptee + quantite_refusee + quantite_en_quarantaine <= quantite_recue);
  END IF;
END $$;

CREATE TABLE IF NOT EXISTS bons_retour (
    id SERIAL PRIMARY KEY,
    numero VARCHAR(40) NOT NULL UNIQUE,
    reception_id INTEGER NOT NULL REFERENCES receptions(id),
    fournisseur_id INTEGER NOT NULL REFERENCES fournisseurs(id),
    date_retour TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    motif TEXT,
    statut VARCHAR(20) NOT NULL DEFAULT 'CREE'
);

CREATE TABLE IF NOT EXISTS lignes_bon_retour (
    id SERIAL PRIMARY KEY,
    bon_retour_id INTEGER NOT NULL REFERENCES bons_retour(id) ON DELETE CASCADE,
    ligne_reception_id INTEGER REFERENCES lignes_reception(id),
    article_id INTEGER NOT NULL REFERENCES articles(id),
    quantite NUMERIC(18,3) NOT NULL CHECK (quantite > 0),
    motif TEXT
);

-- =========================
-- FACTURE FOURNISSEUR / PAIEMENT / RAPPROCHEMENT
-- =========================
CREATE TABLE IF NOT EXISTS factures_fournisseur (
    id SERIAL PRIMARY KEY,
    numero_facture VARCHAR(80) NOT NULL,
    fournisseur_id INTEGER NOT NULL REFERENCES fournisseurs(id),
    bon_commande_id INTEGER NOT NULL REFERENCES bons_commande(id),
    date_facture DATE NOT NULL,
    montant_total NUMERIC(18,2) NOT NULL CHECK (montant_total >= 0),
    statut VARCHAR(30) NOT NULL DEFAULT 'SAISIE', -- SAISIE/BLOQUEE/A_VALIDER_EXCEPTION/VALIDEE/PAYEE_PARTIEL/PAYEE
    motif_blocage TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (fournisseur_id, numero_facture)
);

CREATE TABLE IF NOT EXISTS lignes_facture_fournisseur (
    id SERIAL PRIMARY KEY,
    facture_id INTEGER NOT NULL REFERENCES factures_fournisseur(id) ON DELETE CASCADE,
    ligne_bon_commande_id INTEGER NOT NULL REFERENCES lignes_bon_commande(id),
    article_id INTEGER NOT NULL REFERENCES articles(id),
    quantite_facturee NUMERIC(18,3) NOT NULL CHECK (quantite_facturee > 0),
    prix_unitaire NUMERIC(18,2) NOT NULL CHECK (prix_unitaire >= 0),
    montant_ligne NUMERIC(18,2) NOT NULL CHECK (montant_ligne >= 0)
);

CREATE TABLE IF NOT EXISTS paiements_fournisseur (
    id SERIAL PRIMARY KEY,
    facture_id INTEGER NOT NULL REFERENCES factures_fournisseur(id),
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    date_paiement DATE NOT NULL,
    mode_paiement VARCHAR(40),
    reference_paiement VARCHAR(80),
    est_paiement_surplus BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================
-- STOCK / MOUVEMENTS / INVENTAIRE
-- =========================
CREATE TABLE IF NOT EXISTS emplacements_stock (
    id SERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    libelle VARCHAR(120) NOT NULL,
    type_emplacement VARCHAR(20) NOT NULL DEFAULT 'DISPONIBLE' -- DISPONIBLE / QUARANTAINE
);

CREATE TABLE IF NOT EXISTS mouvements_stock (
    id SERIAL PRIMARY KEY,
    article_id INTEGER NOT NULL REFERENCES articles(id),
    type_mouvement VARCHAR(20) NOT NULL, -- RECEPTION/SORTIE/TRANSFERT/RETOUR/REBUT/AJUSTEMENT
    quantite NUMERIC(18,3) NOT NULL CHECK (quantite > 0),
    sens VARCHAR(10) NOT NULL,            -- IN / OUT
    emplacement_source_id INTEGER REFERENCES emplacements_stock(id),
    emplacement_cible_id INTEGER REFERENCES emplacements_stock(id),
    document_type VARCHAR(40),            -- BC/RECEPTION/FACTURE/LIVRAISON/INVENTAIRE...
    document_id INTEGER,
    motif TEXT,
    created_by INTEGER REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS inventaires (
    id SERIAL PRIMARY KEY,
    numero VARCHAR(40) NOT NULL UNIQUE,
    date_inventaire DATE NOT NULL DEFAULT CURRENT_DATE,
    statut VARCHAR(20) NOT NULL DEFAULT 'BROUILLON', -- BROUILLON/VALIDE
    created_by INTEGER REFERENCES users(id),
    validated_by INTEGER REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    validated_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS lignes_inventaire (
    id SERIAL PRIMARY KEY,
    inventaire_id INTEGER NOT NULL REFERENCES inventaires(id) ON DELETE CASCADE,
    article_id INTEGER NOT NULL REFERENCES articles(id),
    stock_theorique NUMERIC(18,3) NOT NULL DEFAULT 0,
    stock_compte NUMERIC(18,3) NOT NULL DEFAULT 0,
    ecart NUMERIC(18,3) NOT NULL DEFAULT 0,
    mettre_en_quarantaine BOOLEAN NOT NULL DEFAULT FALSE
);

-- =========================
-- VENTES
-- =========================
CREATE TABLE IF NOT EXISTS clients (
    id SERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    nom VARCHAR(150) NOT NULL,
    email VARCHAR(254),
    telephone VARCHAR(40),
    adresse TEXT,
    actif BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS devis_clients (
    id SERIAL PRIMARY KEY,
    numero VARCHAR(40) NOT NULL UNIQUE,
    client_id INTEGER NOT NULL REFERENCES clients(id),
    date_devis DATE NOT NULL DEFAULT CURRENT_DATE,
    statut VARCHAR(20) NOT NULL DEFAULT 'BROUILLON', -- BROUILLON/ENVOYE/ACCEPTE/REFUSE
    montant_total NUMERIC(18,2) NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS lignes_devis_client (
    id SERIAL PRIMARY KEY,
    devis_id INTEGER NOT NULL REFERENCES devis_clients(id) ON DELETE CASCADE,
    article_id INTEGER NOT NULL REFERENCES articles(id),
    quantite NUMERIC(18,3) NOT NULL CHECK (quantite > 0),
    prix_unitaire NUMERIC(18,2) NOT NULL CHECK (prix_unitaire >= 0)
);

CREATE TABLE IF NOT EXISTS commandes_client (
    id SERIAL PRIMARY KEY,
    numero VARCHAR(40) NOT NULL UNIQUE,
    client_id INTEGER NOT NULL REFERENCES clients(id),
    devis_id INTEGER REFERENCES devis_clients(id),
    date_commande DATE NOT NULL DEFAULT CURRENT_DATE,
    statut VARCHAR(20) NOT NULL DEFAULT 'CONFIRMEE', -- CONFIRMEE/RESERVEE/LIVREE/FACTUREE/CLOTUREE
    montant_total NUMERIC(18,2) NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS lignes_commande_client (
    id SERIAL PRIMARY KEY,
    commande_client_id INTEGER NOT NULL REFERENCES commandes_client(id) ON DELETE CASCADE,
    article_id INTEGER NOT NULL REFERENCES articles(id),
    quantite NUMERIC(18,3) NOT NULL CHECK (quantite > 0),
    quantite_reservee NUMERIC(18,3) NOT NULL DEFAULT 0,
    quantite_livree NUMERIC(18,3) NOT NULL DEFAULT 0,
    prix_unitaire NUMERIC(18,2) NOT NULL CHECK (prix_unitaire >= 0)
);

CREATE TABLE IF NOT EXISTS livraisons_client (
    id SERIAL PRIMARY KEY,
    numero VARCHAR(40) NOT NULL UNIQUE,
    commande_client_id INTEGER NOT NULL REFERENCES commandes_client(id),
    date_livraison TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    statut VARCHAR(20) NOT NULL DEFAULT 'LIVREE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS lignes_livraison_client (
    id SERIAL PRIMARY KEY,
    livraison_id INTEGER NOT NULL REFERENCES livraisons_client(id) ON DELETE CASCADE,
    ligne_commande_client_id INTEGER NOT NULL REFERENCES lignes_commande_client(id),
    article_id INTEGER NOT NULL REFERENCES articles(id),
    quantite_livree NUMERIC(18,3) NOT NULL CHECK (quantite_livree > 0)
);

CREATE TABLE IF NOT EXISTS factures_client (
    id SERIAL PRIMARY KEY,
    numero_facture VARCHAR(60) NOT NULL UNIQUE,
    commande_client_id INTEGER NOT NULL REFERENCES commandes_client(id),
    date_facture DATE NOT NULL DEFAULT CURRENT_DATE,
    montant_total NUMERIC(18,2) NOT NULL DEFAULT 0,
    statut VARCHAR(20) NOT NULL DEFAULT 'EMISE' -- EMISE/PAYEE_PARTIEL/PAYEE
);

CREATE TABLE IF NOT EXISTS encaissements_client (
    id SERIAL PRIMARY KEY,
    facture_client_id INTEGER NOT NULL REFERENCES factures_client(id),
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    date_encaissement DATE NOT NULL,
    mode_paiement VARCHAR(40),
    reference VARCHAR(80),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================
-- RECLAMATIONS FOURNISSEUR
-- =========================
CREATE TABLE IF NOT EXISTS reclamations_fournisseur (
    id SERIAL PRIMARY KEY,
    bon_commande_id INTEGER NOT NULL REFERENCES bons_commande(id),
    ligne_bon_commande_id INTEGER NOT NULL REFERENCES lignes_bon_commande(id),
    fournisseur_id INTEGER NOT NULL REFERENCES fournisseurs(id),
    type_reclamation VARCHAR(40) NOT NULL, -- DETERIORATION / MAUVAISE_QUALITE / AUTRE
    commentaire TEXT,
    statut VARCHAR(20) NOT NULL DEFAULT 'OUVERTE',
    email_envoye BOOLEAN NOT NULL DEFAULT FALSE,
    created_by INTEGER REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================
-- AUDIT / NOTIFICATIONS
-- =========================
CREATE TABLE IF NOT EXISTS audit_logs (
    id SERIAL PRIMARY KEY,
    user_id INTEGER REFERENCES users(id),
    action VARCHAR(80) NOT NULL,
    document_type VARCHAR(40),
    document_id INTEGER,
    details TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS notifications (
    id SERIAL PRIMARY KEY,
    user_id INTEGER REFERENCES users(id),
    titre VARCHAR(150) NOT NULL,
    message TEXT NOT NULL,
    lien VARCHAR(255),
    lue BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Index utiles
CREATE INDEX IF NOT EXISTS idx_da_statut ON demandes_achat(statut_id);
CREATE INDEX IF NOT EXISTS idx_lignes_da_demande ON lignes_demande_achat(demande_achat_id);
CREATE INDEX IF NOT EXISTS idx_bc_fournisseur ON bons_commande(fournisseur_id);
CREATE INDEX IF NOT EXISTS idx_receptions_bc ON receptions(bon_commande_id);
CREATE INDEX IF NOT EXISTS idx_mvt_article ON mouvements_stock(article_id);
CREATE INDEX IF NOT EXISTS idx_facture_bc ON factures_fournisseur(bon_commande_id);

-- =========================
-- DONNEES DE REFERENCE (optionnel / a adapter)
-- =========================
INSERT INTO statuts_validation_compte (code, libelle) VALUES
  ('PENDING', 'En attente'),
  ('APPROVED', 'Valide'),
  ('REJECTED', 'Rejete')
ON CONFLICT (code) DO NOTHING;

INSERT INTO roles (code, libelle) VALUES
  ('ADMIN', 'Administrateur'),
  ('DEMANDEUR', 'Demandeur'),
  ('ACHETEUR', 'Acheteur / Service achat'),
  ('RESPONSABLE', 'Responsable validation (N1/N2)'),
  ('FINANCE', 'Finance / DAF'),
  ('DIRECTION', 'Direction générale'),
  ('MAGASINIER', 'Magasinier / Réceptionnaire'),
  ('RECEPTIONNEUR', 'Réceptionneur'),
  ('VENDEUR', 'Commercial / Ventes'),
  ('INVENTORISTE', 'Inventoriste')
ON CONFLICT (code) DO NOTHING;

INSERT INTO statuts_demande_achat (code, libelle) VALUES
  ('BROUILLON', 'Brouillon'),
  ('SOUMISE', 'Soumise'),
  ('EN_VALIDATION', 'En validation'),
  ('APPROUVEE', 'Approuvée'),
  ('REJETEE', 'Rejetée'),
  ('EN_COURS_ACHAT', 'En cours d''achat'),
  ('COMMANDEE', 'Commandée'),
  ('CLOTUREE', 'Clôturée')
ON CONFLICT (code) DO NOTHING;

INSERT INTO statuts_bon_commande (code, libelle) VALUES
  ('BROUILLON', 'Brouillon'),
  ('EN_ATTENTE_APPROBATION', 'En attente d''approbation'),
  ('APPROUVE', 'Approuvé'),
  ('ENVOYE', 'Envoyé au fournisseur'),
  ('PARTIELLEMENT_RECU', 'Partiellement reçu'),
  ('RECU', 'Reçu'),
  ('CLOTURE', 'Clôturé'),
  ('ANNULE', 'Annulé')
ON CONFLICT (code) DO NOTHING;

-- Exemple de paliers (configurables)
INSERT INTO niveaux_validation (code, libelle, montant_min, montant_max, role_code, ordre, actif) VALUES
  ('N1', 'Validation responsable (<= 1 000 000)', 0, 1000000, 'RESPONSABLE', 1, TRUE),
  ('N2', 'Validation finance (<= 5 000 000)', 1000000.01, 5000000, 'FINANCE', 2, TRUE),
  ('N3', 'Validation direction (> 5 000 000)', 5000000.01, NULL, 'DIRECTION', 3, TRUE)
ON CONFLICT (code) DO NOTHING;

INSERT INTO emplacements_stock (code, libelle, type_emplacement) VALUES
  ('DISPO', 'Stock disponible', 'DISPONIBLE'),
  ('QUAR', 'Stock en quarantaine', 'QUARANTAINE')
ON CONFLICT (code) DO NOTHING;

INSERT INTO parametres_systeme (cle, valeur, description) VALUES
  ('VALIDATION_DA_CUMULATIVE', 'true', 'N1 puis N2 puis N3 requis selon le montant'),
  ('MIN_PROFORMAS', '3', 'Nombre minimum de proformas avant choix fournisseur'),
  ('TOLERANCE_PRIX_PCT', '0', 'Tolérance de prix facture/BC en %; zéro = contrôle strict, valeur à confirmer'),
  ('TOLERANCE_QTE_PCT', '0', 'Tolérance de quantité facturée/réceptionnée en %; valeur à confirmer'),
  ('SEUIL_COMPARAISON_PRIX_PCT', '0', 'Tolérance de comparaison du prix des proformas; valeur à confirmer'),
  ('SEUIL_COMPARAISON_LIVRAISON_JOURS', '0', 'Tolérance de comparaison du délai de livraison; valeur à confirmer'),
  ('SEUIL_COMPARAISON_PAIEMENT_JOURS', '0', 'Tolérance de comparaison du délai de paiement; valeur à confirmer'),
  ('CHOIX_FOURNISSEUR_FINAL_ROLE', 'DIRECTION', 'Rôle responsable du choix final du fournisseur')
ON CONFLICT (cle) DO NOTHING;

-- =========================
-- VUES UTILES (comparatif / suivi)
-- =========================
-- Comparatif proformas par demande (base du "caspier"/tableau comparatif)
CREATE OR REPLACE VIEW v_comparatif_proformas AS
SELECT
  p.demande_achat_id,
  da.numero AS numero_da,
  p.id AS proforma_id,
  f.nom AS fournisseur,
  p.reference_proforma,
  p.montant_total,
  p.delai_livraison_jours,
  p.delai_paiement_jours,
  p.conditions,
  p.qualite_note,
  p.statut,
  (p.montant_total - MIN(p.montant_total) OVER (PARTITION BY p.demande_achat_id)) AS ecart_prix_vs_min,
  (p.delai_livraison_jours - MIN(p.delai_livraison_jours) OVER (PARTITION BY p.demande_achat_id)) AS ecart_delai_vs_min,
  (p.delai_paiement_jours - MAX(p.delai_paiement_jours) OVER (PARTITION BY p.demande_achat_id)) AS ecart_paiement_vs_max
FROM proformas_fournisseur p
JOIN demandes_achat da ON da.id = p.demande_achat_id
JOIN fournisseurs f ON f.id = p.fournisseur_id;

-- Suivi quantites BC / reception / facture (base du rapprochement 3 pieces)
CREATE OR REPLACE VIEW v_suivi_lignes_bc AS
WITH reception_totals AS (
  SELECT
    lr.ligne_bon_commande_id,
    SUM(lr.quantite_recue) AS quantite_recue,
    SUM(lr.quantite_acceptee) AS quantite_acceptee,
    SUM(lr.quantite_refusee) AS quantite_refusee
  FROM lignes_reception lr
  JOIN receptions r ON r.id = lr.reception_id
  WHERE r.statut = 'VALIDEE'
  GROUP BY lr.ligne_bon_commande_id
), invoice_totals AS (
  SELECT
    lf.ligne_bon_commande_id,
    SUM(lf.quantite_facturee) AS quantite_facturee
  FROM lignes_facture_fournisseur lf
  GROUP BY lf.ligne_bon_commande_id
)
SELECT
  lbc.id AS ligne_bon_commande_id,
  bc.id AS bon_commande_id,
  bc.numero AS numero_bc,
  bc.fournisseur_id,
  lbc.article_id,
  a.libelle AS article,
  lbc.quantite_commandee,
  COALESCE(rt.quantite_recue, 0) AS quantite_recue,
  COALESCE(rt.quantite_acceptee, 0) AS quantite_acceptee,
  COALESCE(rt.quantite_refusee, 0) AS quantite_refusee,
  COALESCE(it.quantite_facturee, 0) AS quantite_facturee,
  GREATEST(lbc.quantite_commandee - COALESCE(rt.quantite_acceptee, 0), 0) AS reliquat
FROM lignes_bon_commande lbc
JOIN bons_commande bc ON bc.id = lbc.bon_commande_id
JOIN articles a ON a.id = lbc.article_id
LEFT JOIN reception_totals rt ON rt.ligne_bon_commande_id = lbc.id
LEFT JOIN invoice_totals it ON it.ligne_bon_commande_id = lbc.id;

COMMIT;
