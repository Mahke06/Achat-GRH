package com.achat.backend.modules.achat.service;

import com.achat.backend.modules.achat.entity.*;
import com.achat.backend.modules.achat.repository.*;

import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import com.achat.backend.modules.notification.service.NotificationService;
import com.achat.backend.common.HrTime;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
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
    private final ObjectProvider<JavaMailSender> mailSenders;
    private final boolean mailEnabled;
    private final String mailFrom;

    public AchatWorkflowService(JdbcTemplate jdbc, DemandeAchatRepository demandes, LigneDemandeAchatRepository lignesDa,
            ProformaFournisseurRepository proformas, LigneProformaRepository lignesProforma,
            BonCommandeRepository bcs, LigneBonCommandeRepository lignesBc, StatutBonCommandeRepository statutsBc,
            ReceptionRepository receptions, LigneReceptionRepository lignesReception,
            FactureFournisseurRepository factures, LigneFactureFournisseurRepository lignesFacture, AuditService audit,
            NotificationService notifications, ObjectProvider<JavaMailSender> mailSenders,
            @Value("${achat.mail.enabled:false}") boolean mailEnabled, @Value("${achat.mail.from:}") String mailFrom) {
        this.jdbc = jdbc; this.demandes = demandes; this.lignesDa = lignesDa; this.proformas = proformas; this.lignesProforma = lignesProforma;
        this.bcs = bcs; this.lignesBc = lignesBc; this.statutsBc = statutsBc; this.receptions = receptions; this.lignesReception = lignesReception;
        this.factures = factures; this.lignesFacture = lignesFacture; this.audit = audit; this.notifications = notifications;
        this.mailSenders = mailSenders; this.mailEnabled = mailEnabled; this.mailFrom = mailFrom;
    }

    public List<Map<String, Object>> fournisseursActifs() {
        return jdbc.queryForList("SELECT id, code, nom, email, telephone, adresse FROM fournisseurs WHERE actif=true ORDER BY nom");
    }

    public List<Map<String, Object>> proformasDeDemande(Integer demandeId) {
        List<Map<String, Object>> offers = jdbc.queryForList("""
            SELECT p.id, p.demande_achat_id AS "demandeAchatId", f.nom AS "fournisseurNom", p.fournisseur_id AS "fournisseurId",
                   p.reference_proforma AS "referenceProforma", p.date_proforma AS "dateProforma", p.montant_total AS "montantTotal",
                   p.devise, p.delai_livraison_jours AS "delaiLivraisonJours", p.delai_paiement_jours AS "delaiPaiementJours",
                   p.qualite_note AS "qualiteNote", p.conditions, p.choisie, p.statut,
                   MIN(p.montant_total) OVER () AS "meilleurPrix",
                   MIN(p.delai_livraison_jours) OVER () AS "meilleurDelaiLivraison",
                   MAX(p.delai_paiement_jours) OVER () AS "meilleurDelaiPaiement"
            FROM proformas_fournisseur p JOIN fournisseurs f ON f.id=p.fournisseur_id
            WHERE p.demande_achat_id=? ORDER BY p.montant_total ASC""", demandeId);
        BigDecimal tolerancePrix = parametreDecimal("SEUIL_COMPARAISON_PRIX_PCT");
        BigDecimal toleranceLivraison = parametreDecimal("SEUIL_COMPARAISON_LIVRAISON_JOURS");
        BigDecimal tolerancePaiement = parametreDecimal("SEUIL_COMPARAISON_PAIEMENT_JOURS");
        for (Map<String, Object> offer : offers) {
            BigDecimal price = (BigDecimal) offer.get("montantTotal");
            BigDecimal bestPrice = (BigDecimal) offer.get("meilleurPrix");
            int leadDays = ((Number) offer.get("delaiLivraisonJours")).intValue();
            int bestLead = ((Number) offer.get("meilleurDelaiLivraison")).intValue();
            int payDays = ((Number) offer.get("delaiPaiementJours")).intValue();
            int bestPay = ((Number) offer.get("meilleurDelaiPaiement")).intValue();
            offer.put("ecartPrix", price.subtract(bestPrice));
            offer.put("ecartLivraisonJours", leadDays - bestLead);
            offer.put("ecartPaiementJours", bestPay - payDays);
            BigDecimal allowedPrice = bestPrice.multiply(tolerancePrix).divide(new BigDecimal("100"));
            offer.put("prixEquivalent", price.subtract(bestPrice).compareTo(allowedPrice) <= 0);
            offer.put("livraisonEquivalente", BigDecimal.valueOf(leadDays - bestLead).compareTo(toleranceLivraison) <= 0);
            offer.put("paiementEquivalent", BigDecimal.valueOf(bestPay - payDays).compareTo(tolerancePaiement) <= 0);
        }
        return offers;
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
        if (!"APPROUVEE".equals(da.getStatut().getCode())) throw new ResponseStatusException(HttpStatus.CONFLICT, "La demande doit être approuvée avant la consultation fournisseur.");
        if (lignes == null || lignes.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lignes proforma obligatoires.");
        Integer fournisseurActif = jdbc.queryForObject("SELECT COUNT(*) FROM fournisseurs WHERE id=? AND actif=true", Integer.class, fournisseurId);
        if (fournisseurActif == null || fournisseurActif == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fournisseur introuvable ou inactif.");
        List<LigneDemandeAchatEntity> requestLines = lignesDa.findByDemandeAchatIdOrderByIdAsc(demandeId);
        Map<Integer, LigneDemandeAchatEntity> requestLineById = new HashMap<>();
        requestLines.forEach(line -> requestLineById.put(line.getId(), line));
        Set<Integer> coveredLines = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO;
        for (var l : lignes) {
            Integer requestLineId = toInt(l.get("ligneDemandeAchatId"));
            LigneDemandeAchatEntity requestLine = requestLineById.get(requestLineId);
            BigDecimal quantity = toBig(l.get("quantite"));
            BigDecimal unitPrice = toBig(l.get("prixUnitaire"));
            if (requestLine == null || !Objects.equals(requestLine.getArticleId(), toInt(l.get("articleId")))
                    || requestLine.getQuantite().compareTo(quantity) != 0 || !coveredLines.add(requestLineId)
                    || unitPrice.compareTo(BigDecimal.ZERO) < 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chaque proforma doit reprendre exactement une fois chaque ligne de la demande.");
            total = total.add(quantity.multiply(unitPrice));
        }
        if (coveredLines.size() != requestLineById.size()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La proforma doit couvrir toutes les lignes de la demande.");
        ProformaFournisseurEntity p = proformas.save(new ProformaFournisseurEntity(demandeId, fournisseurId, reference, LocalDate.now(),
                delaiLivraisonJours == null ? 0 : delaiLivraisonJours, delaiPaiementJours == null ? 0 : delaiPaiementJours, conditions, qualiteNote, total, HrTime.now()));
        for (var l : lignes) {
            BigDecimal q = toBig(l.get("quantite")); BigDecimal pu = toBig(l.get("prixUnitaire"));
            lignesProforma.save(new LigneProformaEntity(p.getId(), toInt(l.get("ligneDemandeAchatId")), toInt(l.get("articleId")), q, pu));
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
        List<String> steps = List.of("DEMANDEUR", "RECEPTIONNEUR", "FINANCE", "DIRECTION");
        if (!steps.contains(role)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Étape de choix inconnue.");
        boolean roleMatch = actor != null && actor.getRoles().stream().anyMatch(r -> r.equalsIgnoreCase(role)
                || ("RECEPTIONNEUR".equals(role) && r.equalsIgnoreCase("MAGASINIER")));
        if (actor == null || (!roleMatch && actor.getRoles().stream().noneMatch(r -> r.equalsIgnoreCase("ADMIN"))))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Vous ne pouvez pas décider pour ce rôle.");
        if (!List.of("RETENU", "REJETE").contains(decision == null ? "" : decision.toUpperCase()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La décision doit être RETENU ou REJETE.");
        decision = decision.toUpperCase();
        if (commentaire == null || commentaire.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Un commentaire de décision est obligatoire.");
        ProformaFournisseurEntity p = proformas.findById(proformaId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Proforma introuvable."));
        if (!Objects.equals(p.getDemandeAchatId(), demandeId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Proforma hors demande.");
        for (int i = 0; i < steps.indexOf(role); i++) {
            Integer prior = jdbc.queryForObject("SELECT COUNT(*) FROM choix_fournisseur_da WHERE demande_achat_id=? AND acteur_role=? AND decision='RETENU'", Integer.class, demandeId, steps.get(i));
            if (prior == null || prior == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "L'étape " + steps.get(i) + " doit retenir une offre avant votre décision.");
        }
        Integer already = jdbc.queryForObject("SELECT COUNT(*) FROM choix_fournisseur_da WHERE demande_achat_id=? AND acteur_role=?", Integer.class, demandeId, role);
        if (already != null && already > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette étape a déjà rendu sa décision.");
        jdbc.update("""
            INSERT INTO choix_fournisseur_da(demande_achat_id,proforma_id,acteur_role,acteur_user_id,decision,priorite_appliquee,commentaire,created_at)
            VALUES (?,?,?,?,?,?,?,NOW())""", demandeId, proformaId, role, actor.getId(),
                decision==null?"RETENU":decision, priorite, commentaire);
        // if DG/admin marks RETENU -> flag chosen
        if ("DIRECTION".equals(role) && "RETENU".equalsIgnoreCase(decision)) {
            jdbc.update("UPDATE proformas_fournisseur SET choisie=false WHERE demande_achat_id=?", demandeId);
            jdbc.update("UPDATE proformas_fournisseur SET choisie=true, statut='RETENUE' WHERE id=?", proformaId);
            jdbc.update("UPDATE proformas_fournisseur SET statut='REJETEE' WHERE demande_achat_id=? AND id<>?", demandeId, proformaId);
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
        int minProformas = parametreDecimal("MIN_PROFORMAS").intValueExact();
        if (distinct == null || distinct < minProformas) throw new ResponseStatusException(HttpStatus.CONFLICT, "Minimum " + minProformas + " proformas de fournisseurs différents requis.");
        for (String step : List.of("DEMANDEUR", "RECEPTIONNEUR", "FINANCE")) {
            Integer retained = jdbc.queryForObject("SELECT COUNT(*) FROM choix_fournisseur_da WHERE demande_achat_id=? AND acteur_role=? AND decision='RETENU'", Integer.class, da.getId(), step);
            if (retained == null || retained == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Décision de l'étape " + step + " requise avant le choix final DG.");
        }
        // DG choice
        Integer dg = jdbc.queryForObject("SELECT COUNT(*) FROM choix_fournisseur_da WHERE demande_achat_id=? AND acteur_role='DIRECTION' AND decision='RETENU' AND proforma_id=?", Integer.class, da.getId(), proformaId);
        Boolean choisie = jdbc.queryForObject("SELECT choisie FROM proformas_fournisseur WHERE id=?", Boolean.class, proformaId);
        if (dg == null || dg == 0)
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
                   l.quantite_commandee AS "quantiteCommandee", l.prix_unitaire AS "prixUnitaire",
                   (l.quantite_commandee*l.prix_unitaire+l.taxe) AS "montantLigne",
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
        String bcStatus = jdbc.queryForObject("SELECT code FROM statuts_bon_commande WHERE id=?", String.class, bc.getStatutId());
        if (!List.of("APPROUVE", "ENVOYE", "PARTIELLEMENT_RECU").contains(bcStatus))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le bon de commande doit être approuvé avant toute réception.");
        String numero = "BR-" + java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(java.time.LocalDateTime.now());
        ReceptionEntity r = receptions.save(new ReceptionEntity(numero, bcId, bc.getFournisseurId(), numeroBl, HrTime.now(),
                actor.getId(), commentaire));
        Set<Integer> seenBcLines = new HashSet<>();
        for (var l : lignes) {
            BigDecimal recue = toBig(l.get("quantiteRecue"));
            BigDecimal acceptee = toBig(l.get("quantiteAcceptee"));
            BigDecimal refusee = toBig(l.get("quantiteRefusee"));
            BigDecimal quar = toBig(l.get("quantiteQuarantaine"));
            String motif = (String) l.get("motifRefus");
            if (recue.compareTo(BigDecimal.ZERO) < 0 || acceptee.compareTo(BigDecimal.ZERO) < 0 || refusee.compareTo(BigDecimal.ZERO) < 0 || quar.compareTo(BigDecimal.ZERO) < 0
                    || acceptee.add(refusee).add(quar).compareTo(recue) > 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Les quantités reçue, acceptée, refusée et en quarantaine sont incohérentes.");
            }
            Integer ligneBcId = toInt(l.get("ligneBonCommandeId"));
            Integer articleId = toInt(l.get("articleId"));
            if (recue.compareTo(BigDecimal.ZERO) <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chaque ligne de réception doit avoir une quantité reçue positive.");
            if (!seenBcLines.add(ligneBcId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Une ligne de BC ne peut apparaître qu'une fois par réception.");
            if (refusee.compareTo(BigDecimal.ZERO) > 0 && (motif == null || motif.isBlank()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le motif de refus est obligatoire pour une quantité refusée.");
            Integer matching = jdbc.queryForObject("SELECT COUNT(*) FROM lignes_bon_commande WHERE id=? AND bon_commande_id=? AND article_id=?", Integer.class, ligneBcId, bcId, articleId);
            if (matching == null || matching == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La ligne de réception doit appartenir au BC et à l'article indiqués.");
            lignesReception.save(new LigneReceptionEntity(r.getId(), ligneBcId, articleId, recue, acceptee, refusee, quar, motif));
        }
        audit.log(actor.getId(), "RECEPTION_CREEE", "RECEPTION", r.getId(), "BC #"+bcId);
        return Map.of("id", r.getId(), "numero", r.getNumero());
    }

    @Transactional
    public Map<String, Object> validerReception(Integer receptionId, AuthUserPrincipal actor) {
        requireRole(actor, "MAGASINIER","RECEPTIONNEUR","ADMIN");
        jdbc.queryForObject("SELECT id FROM receptions WHERE id=? FOR UPDATE", Integer.class, receptionId);
        ReceptionEntity r = receptions.findById(receptionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Réception introuvable."));
        if (!"BROUILLON".equals(r.getStatut())) throw new ResponseStatusException(HttpStatus.CONFLICT, "La réception n'est pas en brouillon.");
        jdbc.queryForObject("SELECT id FROM bons_commande WHERE id=? FOR UPDATE", Integer.class, r.getBonCommandeId());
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
            BigDecimal alreadyQuarantined = jdbc.queryForObject("""
                SELECT COALESCE(SUM(lr.quantite_en_quarantaine),0) FROM lignes_reception lr
                JOIN receptions rec ON rec.id=lr.reception_id
                WHERE rec.bon_commande_id=? AND lr.ligne_bon_commande_id=? AND rec.stock_applique=true""",
                    BigDecimal.class, r.getBonCommandeId(), l.getLigneBonCommandeId());
            BigDecimal remaining = ordered.subtract((alreadyAccepted == null ? BigDecimal.ZERO : alreadyAccepted)
                    .add(alreadyQuarantined == null ? BigDecimal.ZERO : alreadyQuarantined));
            boolean surplusAutorise = Boolean.TRUE.equals(jdbc.queryForObject("SELECT surplus_reception_autorise FROM articles WHERE id=?", Boolean.class, l.getArticleId()));
            BigDecimal acceptedAndQuarantined = l.getQuantiteAcceptee().add(l.getQuantiteEnQuarantaine());
            if (!surplusAutorise && acceptedAndQuarantined.compareTo(remaining) > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Quantité gardée en stock supérieure au BC pour l'article #"+l.getArticleId()+" (reste "+remaining+")");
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
            // Les quantités refusées n'ont jamais intégré le stock de l'entreprise.
        }
        // auto bon de retour si refus
        boolean hasRefus = lignes.stream().anyMatch(l -> l.getQuantiteRefusee() != null && l.getQuantiteRefusee().compareTo(BigDecimal.ZERO) > 0);
        if (hasRefus) creerBonRetour(receptionId, actor, "Retour automatique (refus à réception)");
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
        BigDecimal tolerancePrixPct = parametreDecimal("TOLERANCE_PRIX_PCT");
        BigDecimal toleranceQtePct = parametreDecimal("TOLERANCE_QTE_PCT");
        BigDecimal total = BigDecimal.ZERO;
        for (var l : lignes) total = total.add(toBig(l.get("quantiteFacturee")).multiply(toBig(l.get("prixUnitaire"))));
        FactureFournisseurEntity f = factures.save(new FactureFournisseurEntity(numeroFacture, bc.getFournisseurId(), bc.getId(), dateFacture, total, HrTime.now()));
        String blocage = null;
        Map<Integer, BigDecimal> qtesFactureCourante = new HashMap<>();
        for (var l : lignes) {
            Integer lbcId = toInt(l.get("ligneBonCommandeId"));
            BigDecimal qFact = toBig(l.get("quantiteFacturee"));
            BigDecimal pu = toBig(l.get("prixUnitaire"));
            if (qFact.compareTo(BigDecimal.ZERO) <= 0 || pu.compareTo(BigDecimal.ZERO) < 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantité facturée et prix unitaire invalides.");
            BigDecimal montant = qFact.multiply(pu);
            Integer articleId = jdbc.query("SELECT article_id FROM lignes_bon_commande WHERE id=? AND bon_commande_id=?", rs -> rs.next() ? rs.getInt(1) : null, lbcId, bonCommandeId);
            if (articleId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La ligne facturée n'appartient pas à ce bon de commande.");
            lignesFacture.save(new LigneFactureFournisseurEntity(f.getId(), lbcId, articleId, qFact, pu, montant));
            BigDecimal qAcceptee = jdbc.queryForObject("""
                SELECT COALESCE(SUM(lr.quantite_acceptee),0) FROM lignes_reception lr
                JOIN receptions r ON r.id=lr.reception_id WHERE r.bon_commande_id=? AND lr.ligne_bon_commande_id=? AND r.stock_applique=true""",
                    BigDecimal.class, bonCommandeId, lbcId);
            BigDecimal dejaFact = jdbc.queryForObject("SELECT COALESCE(SUM(quantite_facturee),0) FROM lignes_facture_fournisseur WHERE ligne_bon_commande_id=? AND facture_id <> ?", BigDecimal.class, lbcId, f.getId());
            BigDecimal puBc = jdbc.queryForObject("SELECT prix_unitaire FROM lignes_bon_commande WHERE id=?", BigDecimal.class, lbcId);
            if (qAcceptee == null) qAcceptee = BigDecimal.ZERO;
            if (dejaFact == null) dejaFact = BigDecimal.ZERO;
            BigDecimal maxQte = qAcceptee.multiply(BigDecimal.ONE.add(toleranceQtePct.divide(new BigDecimal("100"))));
            BigDecimal factureCourante = qtesFactureCourante.merge(lbcId, qFact, BigDecimal::add);
            BigDecimal totalFacture = dejaFact.add(factureCourante);
            if (totalFacture.compareTo(maxQte) > 0) blocage = "Quantité facturée ("+totalFacture+") > quantité acceptée tolérée ("+maxQte+")";
            if (puBc != null && pu.subtract(puBc).abs().compareTo(puBc.abs().multiply(tolerancePrixPct).divide(new BigDecimal("100"))) > 0)
                blocage = (blocage==null?"":blocage+"; ") + "Écart de prix supérieur à la tolérance ("+tolerancePrixPct+"%)";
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
        if (commentaire == null || commentaire.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le motif de l'exception financière est obligatoire.");
        jdbc.update("UPDATE factures_fournisseur SET statut='A_PAYER', motif_blocage = COALESCE(motif_blocage,'') || ' | Exception autorisée par ' || ? || ': ' || ? WHERE id=?", actor.getUsername(), commentaire.trim(), factureId);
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
        Map<String, Object> terms = jdbc.queryForMap("""
            SELECT COALESCE(bc.delai_paiement_jours,0) AS delay_days, f.date_facture
            FROM factures_fournisseur f JOIN bons_commande bc ON bc.id=f.bon_commande_id WHERE f.id=?""", factureId);
        int delayDays = ((Number) terms.get("delay_days")).intValue();
        Object rawInvoiceDate = terms.get("date_facture");
        LocalDate invoiceDate = rawInvoiceDate instanceof LocalDate date ? date : ((java.sql.Date) rawInvoiceDate).toLocalDate();
        BigDecimal surplusAmount = jdbc.queryForObject("""
            WITH current_invoice AS (
              SELECT ligne_bon_commande_id, SUM(quantite_facturee) AS qty
              FROM lignes_facture_fournisseur WHERE facture_id=? GROUP BY ligne_bon_commande_id
            ), prior_invoices AS (
              SELECT lf.ligne_bon_commande_id, SUM(lf.quantite_facturee) AS qty
              FROM lignes_facture_fournisseur lf JOIN factures_fournisseur f ON f.id=lf.facture_id
              WHERE f.bon_commande_id=? AND f.id<?
              GROUP BY lf.ligne_bon_commande_id
            )
            SELECT COALESCE(SUM(
              GREATEST(COALESCE(prev.qty,0)+cur.qty-lbc.quantite_commandee,0)
              - GREATEST(COALESCE(prev.qty,0)-lbc.quantite_commandee,0)
            )*lbc.prix_unitaire,0)
            FROM current_invoice cur JOIN lignes_bon_commande lbc ON lbc.id=cur.ligne_bon_commande_id
            LEFT JOIN prior_invoices prev ON prev.ligne_bon_commande_id=lbc.id
            WHERE lbc.bon_commande_id=?""", BigDecimal.class, factureId, facture.getBonCommandeId(), factureId, facture.getBonCommandeId());
        if (surplusAmount == null) surplusAmount = BigDecimal.ZERO;
        surplusAmount = surplusAmount.min(facture.getMontantTotal());
        BigDecimal standardAmount = facture.getMontantTotal().subtract(surplusAmount);
        BigDecimal paidInCategory = jdbc.queryForObject("SELECT COALESCE(SUM(montant),0) FROM paiements_fournisseur WHERE facture_id=? AND est_paiement_surplus=?", BigDecimal.class, factureId, surplus);
        BigDecimal categoryRemaining = (surplus ? surplusAmount : standardAmount).subtract(paidInCategory == null ? BigDecimal.ZERO : paidInCategory);
        if (montant.compareTo(categoryRemaining) > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, surplus
                ? "Le paiement dépasse le montant attribuable au surplus accepté (" + categoryRemaining + ")."
                : "Le paiement dépasse le montant attribuable aux quantités commandées (" + categoryRemaining + ").");
        LocalDate paymentDate = datePaiement == null ? LocalDate.now() : datePaiement;
        LocalDate dueDate = invoiceDate.plusDays((long) delayDays * (surplus ? 2 : 1));
        if (paymentDate.isBefore(dueDate)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette partie de la facture est payable à partir du " + dueDate + ".");
        jdbc.update("INSERT INTO paiements_fournisseur(facture_id,montant,date_paiement,mode_paiement,reference_paiement,est_paiement_surplus) VALUES (?,?,?,?,?,?)",
                factureId, montant, paymentDate, mode, reference, surplus);
        BigDecimal newPaid = alreadyPaid.add(montant);
        String statut = newPaid.compareTo(facture.getMontantTotal()) >= 0 ? "PAYEE" : "PAYEE_PARTIEL";
        jdbc.update("UPDATE factures_fournisseur SET statut=? WHERE id=?", statut, factureId);
        audit.log(actor.getId(), "PAIEMENT_FOURNISSEUR", "FACTURE_FOURNISSEUR", factureId, "Paiement "+montant+" ("+statut+")");
        return Map.of("ok", true, "statut", statut, "reste", facture.getMontantTotal().subtract(newPaid));
    }

    @Transactional
    public Map<String, Object> approuverBonCommande(Integer bcId, AuthUserPrincipal actor) {
        requireRole(actor, "RESPONSABLE", "DIRECTION", "ADMIN");
        Map<String, Object> bc = jdbc.queryForMap("SELECT statut_id, created_by, parent_bon_commande_id, numero FROM bons_commande WHERE id=? FOR UPDATE", bcId);
        Integer creator = toInt(bc.get("created_by"));
        if (Objects.equals(creator, actor.getId())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Le créateur ne peut pas approuver son bon de commande.");
        String status = jdbc.queryForObject("SELECT code FROM statuts_bon_commande WHERE id=?", String.class, bc.get("statut_id"));
        if (!List.of("BROUILLON", "EN_ATTENTE_APPROBATION").contains(status))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seul un bon en attente peut être approuvé.");
        jdbc.update("UPDATE bons_commande SET statut_id=(SELECT id FROM statuts_bon_commande WHERE code='APPROUVE'), approved_by=?, approved_at=NOW(), updated_at=NOW() WHERE id=?",
                actor.getId(), bcId);
        Integer parentId = toInt(bc.get("parent_bon_commande_id"));
        Integer rootId = parentId == null ? bcId : parentId;
        jdbc.update("UPDATE bons_commande SET statut_id=(SELECT id FROM statuts_bon_commande WHERE code='CLOTURE'), updated_at=NOW() WHERE (id=? OR parent_bon_commande_id=?) AND id<>?",
                rootId, rootId, bcId);
        audit.log(actor.getId(), "BC_APPROUVE", "BON_COMMANDE", bcId, "Approbation de " + bc.get("numero"));
        notifications.notifyRole("ACHETEUR", "Bon de commande approuvé", "BC " + bc.get("numero") + " peut être transmis au fournisseur.", "/espace/bons-commande");
        return Map.of("ok", true, "statut", "APPROUVE");
    }

    private void requireRole(AuthUserPrincipal actor, String... roles) {
        if (actor == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Non authentifié.");
        for (String r : roles) if (actor.getRoles().stream().anyMatch(x -> x.equalsIgnoreCase(r))) return;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rôle requis: " + String.join("/", roles));
    }

    private BigDecimal parametreDecimal(String cle) {
        String value = jdbc.query("SELECT valeur FROM parametres_systeme WHERE cle=?", rs -> rs.next() ? rs.getString(1) : "0", cle);
        try {
            BigDecimal parsed = new BigDecimal(value);
            if (parsed.compareTo(BigDecimal.ZERO) < 0) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Paramètre numérique invalide: " + cle);
        }
    }
    // -------- Avenant / Réclamation / Bon de retour --------
    @Transactional
    public Map<String, Object> creerAvenant(Integer bcId, AuthUserPrincipal actor, String motif, BigDecimal nouveauMontant, LocalDate nouvelleDateLivraison) {
        requireRole(actor, "ACHETEUR","ADMIN","DIRECTION");
        BonCommandeEntity bc = bcs.findById(bcId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "BC introuvable."));
        String currentStatus = jdbc.queryForObject("SELECT code FROM statuts_bon_commande WHERE id=?", String.class, bc.getStatutId());
        if (!List.of("APPROUVE", "ENVOYE").contains(currentStatus))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seul un BC approuvé et sans réception peut recevoir un avenant.");
        if (motif == null || motif.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le motif de l'avenant est obligatoire.");
        Integer history = jdbc.queryForObject("SELECT (SELECT COUNT(*) FROM receptions WHERE bon_commande_id=?) + (SELECT COUNT(*) FROM factures_fournisseur WHERE bon_commande_id=?)", Integer.class, bcId, bcId);
        if (history != null && history > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Une version ne peut être créée après une réception ou une facture ; utilisez une réclamation fournisseur.");
        Integer rootId = bc.getParentBonCommandeId() == null ? bcId : bc.getParentBonCommandeId();
        Integer version = jdbc.queryForObject("SELECT COALESCE(MAX(version_numero),1)+1 FROM bons_commande WHERE id=? OR parent_bon_commande_id=?", Integer.class, rootId, rootId);
        String number = "BC-" + rootId + "-V" + version;
        Integer pendingStatus = jdbc.queryForObject("SELECT id FROM statuts_bon_commande WHERE code='EN_ATTENTE_APPROBATION'", Integer.class);
        if (pendingStatus == null) throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Statut EN_ATTENTE_APPROBATION manquant.");
        Integer versionId = jdbc.queryForObject("""
            INSERT INTO bons_commande(numero,demande_achat_id,fournisseur_id,proforma_id,statut_id,date_commande,
              date_livraison_prevue,delai_livraison_jours,delai_paiement_jours,conditions_paiement,lieu_livraison,taxes,
              montant_total,version_numero,parent_bon_commande_id,motif_version,created_by,created_at,updated_at)
            SELECT ?,demande_achat_id,fournisseur_id,proforma_id,?,CURRENT_DATE,
              COALESCE(?,date_livraison_prevue),delai_livraison_jours,delai_paiement_jours,conditions_paiement,lieu_livraison,taxes,
              COALESCE(?,montant_total),?,?,?, ?,NOW(),NOW()
            FROM bons_commande WHERE id=? RETURNING id""", Integer.class,
                number, pendingStatus, nouvelleDateLivraison, nouveauMontant, version, rootId, motif.trim(), actor.getId(), bcId);
        jdbc.update("INSERT INTO lignes_bon_commande(bon_commande_id,ligne_demande_achat_id,article_id,quantite_commandee,prix_unitaire,taxe) SELECT ?,ligne_demande_achat_id,article_id,quantite_commandee,prix_unitaire,taxe FROM lignes_bon_commande WHERE bon_commande_id=?",
                versionId, bcId);
        if (nouveauMontant != null) {
            BigDecimal lineSubtotal = jdbc.queryForObject("SELECT COALESCE(SUM(quantite_commandee*prix_unitaire+taxe),0) FROM lignes_bon_commande WHERE bon_commande_id=?", BigDecimal.class, versionId);
            if (nouveauMontant.compareTo(lineSubtotal) < 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le nouveau montant ne peut pas être inférieur au total de ses lignes.");
            jdbc.update("UPDATE bons_commande SET taxes=? WHERE id=?", nouveauMontant.subtract(lineSubtotal), versionId);
        }
        jdbc.update("""
            INSERT INTO bons_commande_avenants(bon_commande_id,numero_avenant,motif,nouveau_montant_total,nouvelle_date_livraison,cree_par,created_at)
            VALUES (?,?,?,?,?,?,NOW())""",
                bcId, "AV-" + bc.getNumero() + "-V" + version, motif.trim(), nouveauMontant, nouvelleDateLivraison, actor.getId());
        audit.log(actor.getId(), "BC_VERSION_CREEE", "BON_COMMANDE", versionId, "Version de " + bc.getNumero() + " en attente d'approbation: " + motif.trim());
        notifications.notifyRole("DIRECTION", "Version de bon de commande à approuver", number + " — " + motif.trim(), "/espace/bons-commande");
        return Map.of("ok", true, "id", versionId, "numero", number, "statut", "EN_ATTENTE_APPROBATION");
    }

    @Transactional
    public Map<String, Object> creerBonRetour(Integer receptionId, AuthUserPrincipal actor, String motif) {
        requireRole(actor, "MAGASINIER","RECEPTIONNEUR","ADMIN");
        jdbc.queryForObject("SELECT id FROM receptions WHERE id=? FOR UPDATE", Integer.class, receptionId);
        ReceptionEntity r = receptions.findById(receptionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Réception introuvable."));
        Integer existingId = jdbc.query("SELECT id FROM bons_retour WHERE reception_id=? ORDER BY id LIMIT 1", rs -> rs.next() ? rs.getInt(1) : null, receptionId);
        if (existingId != null) return Map.of("ok", true, "id", existingId);
        Integer refused = jdbc.queryForObject("SELECT COUNT(*) FROM lignes_reception WHERE reception_id=? AND quantite_refusee>0", Integer.class, receptionId);
        if (refused == null || refused == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Aucune quantité refusée à documenter par un bon de retour.");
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
    public Map<String, Object> creerReclamation(Integer receptionId, Integer ligneBcId, AuthUserPrincipal actor, String type, String commentaire) {
        requireRole(actor, "ACHETEUR","MAGASINIER","ADMIN");
        ReceptionEntity r = receptions.findById(receptionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Réception introuvable."));
        Integer bcId = r.getBonCommandeId();
        if (!List.of("DETERIORATION", "MAUVAISE_QUALITE", "AUTRE").contains(type)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type de réclamation invalide.");
        if (commentaire == null || commentaire.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le commentaire de réclamation est obligatoire.");
        Integer matchingLine = jdbc.queryForObject("SELECT COUNT(*) FROM lignes_bon_commande WHERE id=? AND bon_commande_id=?", Integer.class, ligneBcId, bcId);
        if (matchingLine == null || matchingLine == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La ligne ne correspond pas au bon de commande de la réception.");
        Integer acceptedOnReception = jdbc.queryForObject("SELECT COUNT(*) FROM lignes_reception WHERE reception_id=? AND ligne_bon_commande_id=? AND quantite_acceptee>0", Integer.class, receptionId, ligneBcId);
        if (acceptedOnReception == null || acceptedOnReception == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "La ligne doit avoir été acceptée à la réception pour ouvrir une réclamation qualité.");
        Integer id = jdbc.queryForObject("""
            INSERT INTO reclamations_fournisseur(bon_commande_id,ligne_bon_commande_id,fournisseur_id,type_reclamation,commentaire,statut,email_envoye,created_by,created_at)
            VALUES (?,?,?,?,?,'OUVERTE',false,?,NOW()) RETURNING id""",
                Integer.class, bcId, ligneBcId, r.getFournisseurId(), type, commentaire.trim(), actor.getId());
        String supplierEmail = jdbc.query("SELECT email FROM fournisseurs WHERE id=?", rs -> rs.next() ? rs.getString(1) : null, r.getFournisseurId());
        boolean emailSent = false;
        if (mailEnabled && mailFrom != null && !mailFrom.isBlank() && supplierEmail != null && !supplierEmail.isBlank()) {
            JavaMailSender sender = mailSenders.getIfAvailable();
            if (sender != null) {
                try {
                    SimpleMailMessage message = new SimpleMailMessage();
                    message.setFrom(mailFrom);
                    message.setTo(supplierEmail);
                    message.setSubject("Réclamation fournisseur – BC " + bcId);
                    message.setText("Type : " + type + "\nLigne de commande : " + ligneBcId + "\nRéception : " + r.getNumero() + "\n\n" + commentaire.trim());
                    sender.send(message);
                    emailSent = true;
                    jdbc.update("UPDATE reclamations_fournisseur SET email_envoye=true WHERE id=?", id);
                } catch (MailException ignored) { /* Keep the claim open and visible for manual follow-up. */ }
            }
        }
        audit.log(actor.getId(), emailSent ? "RECLAMATION_EMAIL_ENVOYE" : "RECLAMATION_EMAIL_EN_ATTENTE", "RECLAMATION", id,
                "Type=" + type + "; fournisseur=" + supplierEmail + "; " + commentaire.trim());
        notifications.notifyRole("ACHETEUR", "Réclamation fournisseur", type + " — " + commentaire.trim(), "/espace/bons-commande");
        return Map.of("ok", true, "id", id, "emailEnvoye", emailSent);
    }

    private Integer toInt(Object o) { return o == null ? null : Integer.valueOf(String.valueOf(o)); }
    private BigDecimal toBig(Object o) { return o == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(o)); }
}
