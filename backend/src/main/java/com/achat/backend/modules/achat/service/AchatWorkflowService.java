package com.achat.backend.modules.achat.service;

import com.achat.backend.modules.achat.entity.*;
import com.achat.backend.modules.achat.repository.*;

import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import com.achat.backend.modules.notification.service.NotificationService;
import com.achat.backend.common.HrTime;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class AchatWorkflowService {
    private final JdbcTemplate jdbc;
    private final DemandeAchatRepository demandes;
    private final LigneDemandeAchatRepository lignesDa;
    private final ProformaFournisseurRepository proformas;
    private final LigneProformaRepository lignesProforma;
    private final BonCommandeRepository bcs;
    private final LigneBonCommandeRepository lignesBc;
    private final StatutBonCommandeRepository statutsBc;
    private final ReceptionRepository receptions;
    private final LigneReceptionRepository lignesReception;
    private final FactureFournisseurRepository factures;
    private final LigneFactureFournisseurRepository lignesFacture;
    private final AuditService audit;
    private final NotificationService notifications;

    public AchatWorkflowService(JdbcTemplate jdbc, DemandeAchatRepository demandes, LigneDemandeAchatRepository lignesDa,
            ProformaFournisseurRepository proformas, LigneProformaRepository lignesProforma,
            BonCommandeRepository bcs, LigneBonCommandeRepository lignesBc, StatutBonCommandeRepository statutsBc,
            ReceptionRepository receptions, LigneReceptionRepository lignesReception,
            FactureFournisseurRepository factures, LigneFactureFournisseurRepository lignesFacture, AuditService audit,
            NotificationService notifications) {
        this.jdbc = jdbc; this.demandes = demandes; this.lignesDa = lignesDa; this.proformas = proformas; this.lignesProforma = lignesProforma;
        this.bcs = bcs; this.lignesBc = lignesBc; this.statutsBc = statutsBc; this.receptions = receptions; this.lignesReception = lignesReception;
        this.factures = factures; this.lignesFacture = lignesFacture; this.audit = audit; this.notifications = notifications;
    }

    public List<Map<String, Object>> fournisseursActifs() {
        return jdbc.queryForList("SELECT id, code, nom, email, contact, adresse FROM fournisseurs WHERE actif=true ORDER BY nom");
    }

    public List<Map<String, Object>> proformasDeDemande(Integer demandeId) {
        return jdbc.queryForList("""
            SELECT p.id, p.demande_achat_id AS "demandeAchatId", f.nom AS "fournisseurNom", p.fournisseur_id AS "fournisseurId",
                   p.reference_proforma AS "referenceProforma", p.date_proforma AS "dateProforma", p.montant_total AS "montantTotal",
                   p.devise, p.delai_livraison_jours AS "delaiLivraisonJours", p.conditions, p.choisie
            FROM proformas_fournisseur p JOIN fournisseurs f ON f.id=p.fournisseur_id
            WHERE p.demande_achat_id=? ORDER BY p.montant_total ASC""", demandeId);
    }

    public List<Map<String, Object>> choixDeDemande(Integer demandeId) {
        return jdbc.queryForList("""
            SELECT c.id, c.acteur_role AS "acteurRole", c.decision, c.priorite_appliquee AS "prioriteAppliquee",
                   c.commentaire, c.created_at AS "createdAt", f.nom AS "fournisseurNom"
            FROM choix_fournisseur_da c JOIN proformas_fournisseur p ON p.id=c.proforma_id JOIN fournisseurs f ON f.id=p.fournisseur_id
            WHERE c.demande_achat_id=? ORDER BY c.created_at DESC""", demandeId);
    }

    @Transactional
    public Map<String, Object> creerProforma(Integer demandeId, AuthUserPrincipal actor, Integer fournisseurId, String reference,
            Integer delaiLivraisonJours, Integer delaiPaiementJours, String conditions, String qualiteNote, List<Map<String,Object>> lignes) {
        requireRole(actor, "ACHETEUR","ADMIN");
        var da = demandes.findById(demandeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Demande introuvable."));
        if ("REJETEE".equals(da.getStatut().getCode()) || "CLOTUREE".equals(da.getStatut().getCode()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Demande non modifiable.");
        if (lignes == null || lignes.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lignes proforma obligatoires.");
        BigDecimal total = BigDecimal.ZERO;
        for (var l : lignes) total = total.add(toBig(l.get("quantite")).multiply(toBig(l.get("prixUnitaire"))));
        ProformaFournisseurEntity p = proformas.save(new ProformaFournisseurEntity(demandeId, fournisseurId, reference, LocalDate.now(),
                delaiLivraisonJours == null ? 0 : delaiLivraisonJours, delaiPaiementJours == null ? 0 : delaiPaiementJours, conditions, qualiteNote, total, HrTime.now()));
        for (var l : lignes) {
            BigDecimal q = toBig(l.get("quantite")); BigDecimal pu = toBig(l.get("prixUnitaire"));
            lignesProforma.save(new LigneProformaEntity(p.getId(), null, toInt(l.get("articleId")), q, pu));
        }
        audit.log(actor.getId(), "PROFORMA_CREE", "PROFORMA_FOURNISSEUR", p.getId(), "DA #"+demandeId+" fournisseur #"+fournisseurId+" total="+total);
        return Map.of("id", p.getId(), "montantTotal", total);
    }

    @Transactional
    public Map<String, Object> confirmerBudget(Integer demandeId, AuthUserPrincipal actor, String commentaire) {
        requireRole(actor, "FINANCE","ADMIN");
        var da = demandes.findById(demandeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Demande introuvable."));
        if (!"APPROUVEE".equals(da.getStatut().getCode()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La demande doit être approuvée avant confirmation budget.");
        jdbc.update("""
            INSERT INTO confirmations_budget(demande_achat_id,confirme_par,montant_confirme,commentaire,confirme_le)
            VALUES (?,?,?,?,NOW())""", demandeId, actor.getId(), da.getMontantEstime(), commentaire);
        audit.log(actor.getId(), "BUDGET_CONFIRME", "DEMANDE_ACHAT", demandeId, "Montant confirmé: "+da.getMontantEstime()+" "+(commentaire==null?"":commentaire));
        notifications.notifyRole("ACHETEUR", "Budget confirmé", "Le budget de la DA #"+demandeId+" est confirmé.", "/espace/achats");
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> enregistrerChoix(Integer demandeId, Integer proformaId, String acteurRole, String decision,
            String priorite, String commentaire, AuthUserPrincipal actor) {
        String role = acteurRole == null ? "" : acteurRole.toUpperCase();
        // DG records final choice
        requireRole(actor, "DIRECTION","ADMIN","ACHETEUR","DEMANDEUR","RECEPTIONNEUR","FINANCE","MAGASINIER");
        ProformaFournisseurEntity p = proformas.findById(proformaId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Proforma introuvable."));
        if (!Objects.equals(p.getDemandeAchatId(), demandeId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Proforma hors demande.");
        jdbc.update("""
            INSERT INTO choix_fournisseur_da(demande_achat_id,proforma_id,acteur_role,acteur_user_id,decision,priorite_appliquee,commentaire,created_at)
            VALUES (?,?,?,?,?,?,?,NOW())""", demandeId, proformaId, role, actor.getId(),
                decision==null?"RETENU":decision, priorite, commentaire);
        // if DG/admin marks RETENU -> flag chosen
        if ("DIRECTION".equals(role) || "ADMIN".equals(role) || "RETENU".equalsIgnoreCase(String.valueOf(decision))) {
            jdbc.update("UPDATE proformas_fournisseur SET choisie=false WHERE demande_achat_id=?", demandeId);
            jdbc.update("UPDATE proformas_fournisseur SET choisie=true WHERE id=?", proformaId);
            jdbc.update("UPDATE demandes_achat SET fournisseur_retenu_id=? WHERE id=?", p.getFournisseurId(), demandeId);
        }
        audit.log(actor.getId(), "CHOIX_FOURNISSEUR", "DEMANDE_ACHAT", demandeId, "Proforma #"+proformaId+" role="+role+" decision="+decision);
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> genererBcDepuisProforma(Integer proformaId, AuthUserPrincipal actor) {
        requireRole(actor, "ACHETEUR","ADMIN","DIRECTION");
        ProformaFournisseurEntity p = proformas.findById(proformaId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Proforma introuvable."));
        var da = demandes.findById(p.getDemandeAchatId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "DA introuvable."));
        if (!"APPROUVEE".equals(da.getStatut().getCode()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La demande doit être approuvée avant création du BC.");
        // budget confirmed?
        Integer budgetOk = jdbc.queryForObject("SELECT COUNT(*) FROM confirmations_budget WHERE demande_achat_id=?", Integer.class, da.getId());
        if (budgetOk == null || budgetOk == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Confirmation budget finance requise.");
        // >= 3 distinct suppliers
        Integer distinct = jdbc.queryForObject("SELECT COUNT(DISTINCT fournisseur_id) FROM proformas_fournisseur WHERE demande_achat_id=?", Integer.class, da.getId());
        if (distinct == null || distinct < 3) throw new ResponseStatusException(HttpStatus.CONFLICT, "Minimum 3 proformas de fournisseurs différents requis.");
        // DG choice
        Integer dg = jdbc.queryForObject("SELECT COUNT(*) FROM choix_fournisseur_da WHERE demande_achat_id=? AND acteur_role='DIRECTION' AND decision='RETENU'", Integer.class, da.getId());
        Boolean choisie = jdbc.queryForObject("SELECT choisie FROM proformas_fournisseur WHERE id=?", Boolean.class, proformaId);
        if ((dg == null || dg == 0) && !Boolean.TRUE.equals(choisie))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Choix du fournisseur retenu (DG) requis.");
        if (!Boolean.TRUE.equals(choisie)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette proforma n'est pas retenue. Marquer le choix DG d'abord.");

        StatutBonCommandeEntity st = statutsBc.findByCode("BROUILLON").orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Statut BC BROUILLON manquant"));
        String numero = "BC-" + java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(java.time.LocalDateTime.now());
        BonCommandeEntity bc = bcs.save(new BonCommandeEntity(numero, da.getId(), p.getFournisseurId(), p.getId(), st.getId(),
                LocalDate.now(), p.getDelaiLivraisonJours(), p.getDelaiPaiementJours(), p.getConditions(),
                p.getMontantTotal(), actor.getId(), HrTime.now()));
        List<LigneProformaEntity> lps = lignesProforma.findByProformaId(p.getId());
        for (var lp : lps) {
            lignesBc.save(new LigneBonCommandeEntity(bc.getId(), null, lp.getArticleId(), lp.getQuantite(), lp.getPrixUnitaire()));
        }
        jdbc.update("UPDATE proformas_fournisseur SET choisie = (id = ?) WHERE demande_achat_id=?", proformaId, da.getId());
        jdbc.update("UPDATE demandes_achat SET statut_id = (SELECT id FROM statuts_demande_achat WHERE code='COMMANDEE'), updated_at=NOW() WHERE id=?", da.getId());
        audit.log(actor.getId(), "BC_GENERE", "BON_COMMANDE", bc.getId(), "Depuis proforma #"+proformaId+" DA #"+da.getId());
        notifications.notifyRole("MAGASINIER", "Bon de commande créé", "BC "+numero+" prêt pour réception.", "/espace/bons-commande");
        return Map.of("id", bc.getId(), "numero", bc.getNumero());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listeBonsCommande() {
        return jdbc.queryForList("""
            SELECT bc.id, bc.numero, bc.demande_achat_id AS "demandeAchatId", bc.fournisseur_id AS "fournisseurId",
                   f.nom AS "fournisseurNom", s.libelle AS "statut", s.code AS "statutCode",
                   bc.montant_total AS "montantTotal", bc.date_commande AS "dateCommande", bc.version_numero AS "versionNumero"
            FROM bons_commande bc
            JOIN fournisseurs f ON f.id=bc.fournisseur_id
            JOIN statuts_bon_commande s ON s.id=bc.statut_id
            ORDER BY bc.created_at DESC""");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detailBc(Integer id) {
        Map<String,Object> bc = jdbc.queryForMap("""
            SELECT bc.id, bc.numero, bc.demande_achat_id AS "demandeAchatId", f.nom AS "fournisseurNom", s.code AS "statutCode",
                   s.libelle AS "statutLibelle", bc.montant_total AS "montantTotal", bc.date_commande AS "dateCommande",
                   bc.date_livraison_prevue AS "dateLivraisonPrevue"
            FROM bons_commande bc JOIN fournisseurs f ON f.id=bc.fournisseur_id JOIN statuts_bon_commande s ON s.id=bc.statut_id
            WHERE bc.id=?""", id);
        List<Map<String,Object>> lignes = jdbc.queryForList("""
            SELECT l.id, l.article_id AS "articleId", a.libelle AS "articleLibelle", a.sku, a.unite,
                   l.quantite_commandee AS "quantiteCommandee", l.prix_unitaire AS "prixUnitaire", l.montant_ligne AS "montantLigne",
                   COALESCE((SELECT SUM(lr.quantite_acceptee) FROM lignes_reception lr JOIN receptions r ON r.id=lr.reception_id WHERE r.bon_commande_id=bc.id AND lr.article_id=l.article_id),0) AS "quantiteAcceptee",
                   l.quantite_commandee - COALESCE((SELECT SUM(lr.quantite_acceptee) FROM lignes_reception lr JOIN receptions r ON r.id=lr.reception_id WHERE r.bon_commande_id=bc.id AND lr.article_id=l.article_id),0) AS "reliquat",
                   COALESCE((SELECT SUM(lf.quantite_facturee) FROM lignes_facture_fournisseur lf JOIN factures_fournisseur ff ON ff.id=lf.facture_id WHERE ff.bon_commande_id=bc.id AND lf.article_id=l.article_id),0) AS "quantiteFacturee"
            FROM lignes_bon_commande l
            JOIN bons_commande bc ON bc.id=l.bon_commande_id
            JOIN articles a ON a.id=l.article_id
            WHERE l.bon_commande_id=? ORDER BY l.id""", id);
        bc.put("lignes", lignes);
        return bc;
    }

    public List<Map<String, Object>> receptionsDeBc(Integer bcId) {
        return jdbc.queryForList("""
            SELECT r.id, r.numero, r.date_reception AS "dateReception", r.numero_bl_fournisseur AS "numeroBlFournisseur",
                   r.statut, r.stock_applique AS "stockApplique", r.commentaire
            FROM receptions r WHERE r.bon_commande_id=? ORDER BY r.created_at DESC""", bcId);
    }

    @Transactional
    public Map<String, Object> creerReception(AuthUserPrincipal actor, Integer bcId, String numeroBl, String commentaire, List<Map<String,Object>> lignes) {
        requireRole(actor, "MAGASINIER","RECEPTIONNEUR","ADMIN");
        if (lignes == null || lignes.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lignes de réception obligatoires.");
        BonCommandeEntity bc = bcs.findById(bcId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "BC introuvable."));
        String numero = "BR-" + java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(java.time.LocalDateTime.now());
        ReceptionEntity r = receptions.save(new ReceptionEntity(numero, bcId, bc.getFournisseurId(), numeroBl, HrTime.now(),
                actor.getId(), commentaire));
        for (var l : lignes) {
            BigDecimal recue = toBig(l.get("quantiteRecue"));
            BigDecimal acceptee = toBig(l.get("quantiteAcceptee"));
            BigDecimal refusee = toBig(l.get("quantiteRefusee"));
            BigDecimal quar = toBig(l.get("quantiteQuarantaine"));
            String motif = (String) l.get("motifRefus");
            lignesReception.save(new LigneReceptionEntity(r.getId(), toInt(l.get("ligneBonCommandeId")), toInt(l.get("articleId")), recue, acceptee, refusee, quar, motif));
        }
        audit.log(actor.getId(), "RECEPTION_CREEE", "RECEPTION", r.getId(), "BC #"+bcId);
        return Map.of("id", r.getId(), "numero", r.getNumero());
    }

    @Transactional
    public Map<String, Object> validerReception(Integer receptionId, AuthUserPrincipal actor) {
        requireRole(actor, "MAGASINIER","RECEPTIONNEUR","ADMIN");
        ReceptionEntity r = receptions.findById(receptionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Réception introuvable."));
        if (Boolean.TRUE.equals(r.getStockApplique())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Réception déjà validée (stock déjà appliqué).");
        }
        List<LigneReceptionEntity> lignes = lignesReception.findByReceptionIdOrderByIdAsc(receptionId);
        for (var l : lignes) {
            // control surplus vs BC remaining
            BigDecimal ordered = jdbc.queryForObject("SELECT quantite_commandee FROM lignes_bon_commande WHERE id=?", BigDecimal.class, l.getLigneBonCommandeId());
            BigDecimal alreadyAccepted = jdbc.queryForObject("""
                SELECT COALESCE(SUM(lr.quantite_acceptee),0) FROM lignes_reception lr
                JOIN receptions rec ON rec.id=lr.reception_id
                WHERE rec.bon_commande_id=? AND lr.ligne_bon_commande_id=? AND rec.id <> ? AND rec.stock_applique=true""",
                    BigDecimal.class, r.getBonCommandeId(), l.getLigneBonCommandeId(), receptionId);
            if (alreadyAccepted == null) alreadyAccepted = BigDecimal.ZERO;
            BigDecimal remaining = ordered.subtract(alreadyAccepted);
            boolean surplusAutorise = Boolean.TRUE.equals(jdbc.queryForObject("SELECT surplus_reception_autorise FROM articles WHERE id=?", Boolean.class, l.getArticleId()));
            if (!surplusAutorise && l.getQuantiteAcceptee().compareTo(remaining) > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Surplus non autorisé pour l'article #"+l.getArticleId()+" (reste "+remaining+")");
            }
            if (l.getQuantiteAcceptee().compareTo(BigDecimal.ZERO) > 0) {
                jdbc.update("UPDATE articles SET stock_disponible = stock_disponible + ? WHERE id=?", l.getQuantiteAcceptee(), l.getArticleId());
                jdbc.update("""
                    INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,document_id,motif,created_by,created_at)
                    VALUES (?,'RECEPTION',?,'IN','RECEPTION',?,'Réception validée',?,NOW())""", l.getArticleId(), l.getQuantiteAcceptee(), receptionId, actor.getId());
            }
            if (l.getQuantiteEnQuarantaine().compareTo(BigDecimal.ZERO) > 0) {
                jdbc.update("UPDATE articles SET stock_quarantaine = stock_quarantaine + ? WHERE id=?", l.getQuantiteEnQuarantaine(), l.getArticleId());
                jdbc.update("""
                    INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,document_id,motif,created_by,created_at)
                    VALUES (?,'RECEPTION',?,'IN','RECEPTION',?,'Mise en quarantaine à réception',?,NOW())""", l.getArticleId(), l.getQuantiteEnQuarantaine(), receptionId, actor.getId());
            }
            // refus -> bon retour log
            if (l.getQuantiteRefusee().compareTo(BigDecimal.ZERO) > 0) {
                jdbc.update("INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,document_id,motif,created_by,created_at) VALUES (?,'RETOUR',?,'OUT','RECEPTION',?,'Refus fournisseur',?,NOW())",
                        l.getArticleId(), l.getQuantiteRefusee(), receptionId, actor.getId());
            }
        }
        // auto bon de retour si refus
        boolean hasRefus = lignes.stream().anyMatch(l -> l.getQuantiteRefusee() != null && l.getQuantiteRefusee().compareTo(BigDecimal.ZERO) > 0);
        if (hasRefus) {
            try { creerBonRetour(receptionId, actor, "Retour automatique (refus à réception)"); } catch (Exception ignored) {}
        }
        r.setStatut("VALIDEE");
        r.setStockApplique(true);
        receptions.save(r);
        // update BC status
        Integer remainingLines = jdbc.queryForObject("""
            SELECT COUNT(*) FROM lignes_bon_commande lbc
            WHERE lbc.bon_commande_id = ?
              AND lbc.quantite_commandee > COALESCE((SELECT SUM(lr.quantite_acceptee) FROM lignes_reception lr JOIN receptions rec ON rec.id=lr.reception_id WHERE rec.bon_commande_id=lbc.bon_commande_id AND lr.ligne_bon_commande_id=lbc.id AND rec.stock_applique=true),0)
            """, Integer.class, r.getBonCommandeId());
        String stCode = (remainingLines != null && remainingLines == 0) ? "RECU" : "PARTIELLEMENT_RECU";
        jdbc.update("UPDATE bons_commande SET statut_id=(SELECT id FROM statuts_bon_commande WHERE code=?), updated_at=NOW() WHERE id=?", stCode, r.getBonCommandeId());
        audit.log(actor.getId(), "RECEPTION_VALIDEE", "RECEPTION", receptionId, "Stock appliqué. BC -> "+stCode);
        notifications.notifyRole("ACHETEUR", "Réception validée", "Réception #"+receptionId+" validée ("+stCode+").", "/espace/bons-commande");
        return Map.of("ok", true, "statutBc", stCode);
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> facturesDeBc(Integer bcId) {
        return factures.findByBonCommandeIdOrderByCreatedAtDesc(bcId).stream().map(f -> {
            Map<String,Object> m = new LinkedHashMap<>();
            BigDecimal dejaPaye = jdbc.queryForObject("SELECT COALESCE(SUM(montant),0) FROM paiements_fournisseur WHERE facture_id=?", BigDecimal.class, f.getId());
            if (dejaPaye == null) dejaPaye = BigDecimal.ZERO;
            m.put("id", f.getId()); m.put("numeroFacture", f.getNumeroFacture()); m.put("dateFacture", f.getDateFacture());
            m.put("montantTotal", f.getMontantTotal()); m.put("dejaPaye", dejaPaye);
            m.put("resteAPayer", f.getMontantTotal().subtract(dejaPaye)); m.put("statut", f.getStatut()); m.put("motifBlocage", f.getMotifBlocage());
            return m;
        }).toList();
    }

    @Transactional
    public Map<String, Object> creerFacture(Integer bonCommandeId, AuthUserPrincipal actor, String numeroFacture, LocalDate dateFacture, List<Map<String,Object>> lignes) {
        requireRole(actor, "FINANCE","ADMIN");
        BonCommandeEntity bc = bcs.findById(bonCommandeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "BC introuvable."));
        if (numeroFacture == null || numeroFacture.isBlank() || lignes == null || lignes.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Numéro de facture et lignes obligatoires.");
        BigDecimal total = BigDecimal.ZERO;
        for (var l : lignes) total = total.add(toBig(l.get("quantiteFacturee")).multiply(toBig(l.get("prixUnitaire"))));
        FactureFournisseurEntity f = factures.save(new FactureFournisseurEntity(numeroFacture, bc.getFournisseurId(), bc.getId(), dateFacture, total, HrTime.now()));
        String blocage = null;
        for (var l : lignes) {
            Integer lbcId = toInt(l.get("ligneBonCommandeId"));
            BigDecimal qFact = toBig(l.get("quantiteFacturee"));
            BigDecimal pu = toBig(l.get("prixUnitaire"));
            BigDecimal montant = qFact.multiply(pu);
            Integer articleId = jdbc.queryForObject("SELECT article_id FROM lignes_bon_commande WHERE id=?", Integer.class, lbcId);
            lignesFacture.save(new LigneFactureFournisseurEntity(f.getId(), lbcId, articleId, qFact, pu, montant));
            BigDecimal qAcceptee = jdbc.queryForObject("""
                SELECT COALESCE(SUM(lr.quantite_acceptee),0) FROM lignes_reception lr
                JOIN receptions r ON r.id=lr.reception_id WHERE r.bon_commande_id=? AND lr.ligne_bon_commande_id=? AND r.stock_applique=true""",
                    BigDecimal.class, bonCommandeId, lbcId);
            BigDecimal dejaFact = jdbc.queryForObject("SELECT COALESCE(SUM(quantite_facturee),0) FROM lignes_facture_fournisseur WHERE ligne_bon_commande_id=? AND facture_id <> ?", BigDecimal.class, lbcId, f.getId());
            BigDecimal puBc = jdbc.queryForObject("SELECT prix_unitaire FROM lignes_bon_commande WHERE id=?", BigDecimal.class, lbcId);
            if (qAcceptee == null) qAcceptee = BigDecimal.ZERO;
            if (dejaFact == null) dejaFact = BigDecimal.ZERO;
            if (qFact.add(dejaFact).compareTo(qAcceptee) > 0) blocage = "Quantité facturée ("+qFact.add(dejaFact)+") > quantité acceptée ("+qAcceptee+")";
            if (puBc != null && pu.compareTo(puBc) != 0) blocage = (blocage==null?"":blocage+"; ") + "Prix facturé ("+pu+") != prix BC ("+puBc+")";
        }
        if (blocage != null) {
            jdbc.update("UPDATE factures_fournisseur SET statut='BLOQUEE', motif_blocage=? WHERE id=?", blocage, f.getId());
            audit.log(actor.getId(), "FACTURE_BLOQUEE", "FACTURE_FOURNISSEUR", f.getId(), blocage);
            notifications.notifyRole("FINANCE", "Facture bloquée (écart 3-pièces)", blocage, "/espace/bons-commande");
            return Map.of("id", f.getId(), "statut", "BLOQUEE", "motifBlocage", blocage);
        }
        jdbc.update("UPDATE factures_fournisseur SET statut='A_PAYER' WHERE id=?", f.getId());
        audit.log(actor.getId(), "FACTURE_CREEE", "FACTURE_FOURNISSEUR", f.getId(), "Facture validée 3-pièces");
        return Map.of("id", f.getId(), "statut", "A_PAYER");
    }

    @Transactional
    public Map<String, Object> resoudreLitige(Integer factureId, AuthUserPrincipal actor, String commentaire) {
        requireRole(actor, "FINANCE","ADMIN");
        FactureFournisseurEntity f = factures.findById(factureId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Facture introuvable."));
        if (!"BLOQUEE".equals(f.getStatut())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Facture non bloquée.");
        jdbc.update("UPDATE factures_fournisseur SET statut='A_PAYER', motif_blocage = COALESCE(motif_blocage,'') || ' | Résolu: ' || ? WHERE id=?", commentaire==null?"":commentaire, factureId);
        audit.log(actor.getId(), "FACTURE_LITIGE_RESOLU", "FACTURE_FOURNISSEUR", factureId, commentaire);
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> enregistrerPaiement(Integer factureId, AuthUserPrincipal actor, BigDecimal montant,
            LocalDate datePaiement, String mode, String reference, boolean surplus) {
        requireRole(actor, "FINANCE","ADMIN");
        FactureFournisseurEntity facture = factures.findById(factureId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Facture introuvable."));
        if ("BLOQUEE".equals(facture.getStatut())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Facture bloquée: paiement interdit tant que le litige n'est pas résolu.");
        if (montant == null || montant.compareTo(BigDecimal.ZERO) <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Montant invalide.");
        BigDecimal alreadyPaid = jdbc.queryForObject("SELECT COALESCE(SUM(montant),0) FROM paiements_fournisseur WHERE facture_id=?", BigDecimal.class, factureId);
        if (alreadyPaid == null) alreadyPaid = BigDecimal.ZERO;
        BigDecimal remaining = facture.getMontantTotal().subtract(alreadyPaid);
        if (montant.compareTo(remaining) > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Le paiement dépasse le solde ("+remaining+").");
        jdbc.update("INSERT INTO paiements_fournisseur(facture_id,montant,date_paiement,mode_paiement,reference_paiement,est_paiement_surplus) VALUES (?,?,?,?,?,?)",
                factureId, montant, datePaiement == null ? LocalDate.now() : datePaiement, mode, reference, surplus);
        BigDecimal newPaid = alreadyPaid.add(montant);
        String statut = newPaid.compareTo(facture.getMontantTotal()) >= 0 ? "PAYEE" : "PAYEE_PARTIEL";
        jdbc.update("UPDATE factures_fournisseur SET statut=? WHERE id=?", statut, factureId);
        audit.log(actor.getId(), "PAIEMENT_FOURNISSEUR", "FACTURE_FOURNISSEUR", factureId, "Paiement "+montant+" ("+statut+")");
        return Map.of("ok", true, "statut", statut, "reste", facture.getMontantTotal().subtract(newPaid));
    }

    private void requireRole(AuthUserPrincipal actor, String... roles) {
        if (actor == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Non authentifié.");
        for (String r : roles) if (actor.getRoles().stream().anyMatch(x -> x.equalsIgnoreCase(r))) return;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rôle requis: " + String.join("/", roles));
    }
    // -------- Avenant / Réclamation / Bon de retour --------
    @Transactional
    public Map<String, Object> creerAvenant(Integer bcId, AuthUserPrincipal actor, String motif, BigDecimal nouveauMontant, LocalDate nouvelleDateLivraison) {
        requireRole(actor, "ACHETEUR","ADMIN","DIRECTION");
        BonCommandeEntity bc = bcs.findById(bcId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "BC introuvable."));
        jdbc.update("""
            INSERT INTO bons_commande_avenants(bon_commande_id,numero_avenant,motif,nouveau_montant_total,nouvelle_date_livraison,cree_par,created_at)
            VALUES (?,?,?,?,?,?,NOW())""",
                bcId, "AV-" + bc.getNumero() + "-" + System.currentTimeMillis()%10000, motif, nouveauMontant, nouvelleDateLivraison, actor.getId());
        if (nouveauMontant != null) jdbc.update("UPDATE bons_commande SET montant_total=?, updated_at=NOW() WHERE id=?", nouveauMontant, bcId);
        if (nouvelleDateLivraison != null) jdbc.update("UPDATE bons_commande SET date_livraison_prevue=?, updated_at=NOW() WHERE id=?", nouvelleDateLivraison, bcId);
        audit.log(actor.getId(), "BC_AVENANT", "BON_COMMANDE", bcId, motif);
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> creerBonRetour(Integer receptionId, AuthUserPrincipal actor, String motif) {
        requireRole(actor, "MAGASINIER","RECEPTIONNEUR","ADMIN");
        ReceptionEntity r = receptions.findById(receptionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Réception introuvable."));
        Integer id = jdbc.queryForObject("""
            INSERT INTO bons_retour(numero,reception_id,fournisseur_id,date_retour,motif,statut)
            VALUES (?,?,?,NOW(),?,'CREE') RETURNING id""",
                Integer.class, "RET-" + r.getNumero(), receptionId, r.getFournisseurId(), motif);
        List<LigneReceptionEntity> lignes = lignesReception.findByReceptionIdOrderByIdAsc(receptionId);
        for (var l : lignes) {
            if (l.getQuantiteRefusee().compareTo(BigDecimal.ZERO) > 0) {
                jdbc.update("INSERT INTO lignes_bon_retour(bon_retour_id,ligne_reception_id,article_id,quantite,motif) VALUES (?,?,?,?,?)",
                        id, l.getId(), l.getArticleId(), l.getQuantiteRefusee(), l.getMotifRefus());
            }
        }
        audit.log(actor.getId(), "BON_RETOUR_CREE", "BON_RETOUR", id, motif);
        notifications.notifyRole("ACHETEUR", "Bon de retour créé", "Retour créé pour réception "+r.getNumero(), "/espace/bons-commande");
        return Map.of("ok", true, "id", id);
    }

    @Transactional
    public Map<String, Object> creerReclamation(Integer receptionId, AuthUserPrincipal actor, String objet, String description) {
        requireRole(actor, "ACHETEUR","MAGASINIER","ADMIN");
        ReceptionEntity r = receptions.findById(receptionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Réception introuvable."));
        Integer bcId = r.getBonCommandeId();
        Integer id = jdbc.queryForObject("""
            INSERT INTO reclamations_fournisseur(numero,bon_commande_id,reception_id,fournisseur_id,objet,description,statut,cree_par,created_at)
            VALUES (?,?,?,?,?,?, 'OUVERTE', ?, NOW()) RETURNING id""",
                Integer.class, "REC-" + System.currentTimeMillis()%100000, bcId, receptionId, r.getFournisseurId(), objet, description, actor.getId());
        // "email" trace: on journalise (envoi réel dépend d'un serveur SMTP configuré)
        jdbc.update("INSERT INTO audit_logs(user_id,action,document_type,document_id,details,created_at) VALUES (?,?,?,?,?,NOW())",
                actor.getId(), "RECLAMATION_EMAIL", "RECLAMATION", id, "Réclamation fournisseur notifiée (journalisée): " + objet);
        audit.log(actor.getId(), "RECLAMATION_CREEE", "RECLAMATION", id, objet);
        notifications.notifyRole("ACHETEUR", "Réclamation fournisseur", objet, "/espace/bons-commande");
        return Map.of("ok", true, "id", id);
    }

    private Integer toInt(Object o) { return o == null ? null : Integer.valueOf(String.valueOf(o)); }
    private BigDecimal toBig(Object o) { return o == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(o)); }
}
