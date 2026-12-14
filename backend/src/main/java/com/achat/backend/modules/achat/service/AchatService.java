package com.achat.backend.modules.achat.service;

import com.achat.backend.common.HrTime;
import com.achat.backend.modules.achat.dto.*;
import com.achat.backend.modules.achat.entity.*;
import com.achat.backend.modules.achat.repository.*;
import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AchatService {
    private final DemandeAchatRepository demandes;
    private final LigneDemandeAchatRepository lignes;
    private final StatutDemandeAchatRepository statuts;
    private final ArticleRepository articles;
    private final FournisseurRepository fournisseurs;
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public AchatService(DemandeAchatRepository demandes, LigneDemandeAchatRepository lignes,
            StatutDemandeAchatRepository statuts, ArticleRepository articles, FournisseurRepository fournisseurs, JdbcTemplate jdbc, AuditService audit) {
        this.demandes = demandes; this.lignes = lignes; this.statuts = statuts; this.articles = articles; this.fournisseurs = fournisseurs; this.jdbc = jdbc; this.audit = audit;
    }

    public List<ArticleOptionResponse> articlesActifs() {
        return articles.findByActifTrueOrderByLibelleAsc().stream()
            .map(a -> new ArticleOptionResponse(a.getId(), a.getSku(), a.getLibelle(), a.getUnite(),
                a.isMatierePremiere(), a.isSurplusReceptionAutorise(), a.getStockDisponible(), a.getStockQuarantaine()))
            .toList();
    }

    public List<Map<String, Object>> departementsActifs() {
        return jdbc.queryForList("SELECT id, code, nom FROM departements WHERE actif = TRUE ORDER BY nom");
    }

    @Transactional(readOnly = true)
    public List<DemandeAchatSummaryResponse> mesDemandes(Integer userId) {
        return demandes.findByDemandeurIdOrderByCreatedAtDesc(userId).stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public List<DemandeAchatSummaryResponse> toutesLesDemandes() {
        return demandes.findAllByOrderByCreatedAtDesc().stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public List<DemandeAchatDetailResponse> demandesAValider(AuthUserPrincipal actor) {
        List<Map<String, Object>> activeLevels = jdbc.queryForList("""
            SELECT code, montant_max, role_code, ordre FROM niveaux_validation
            WHERE actif = TRUE ORDER BY ordre
            """);
        if (activeLevels.isEmpty()) return List.of();
        String cumulativeValue = jdbc.query("SELECT valeur FROM parametres_systeme WHERE cle = 'VALIDATION_DA_CUMULATIVE'",
            rs -> rs.next() ? rs.getString(1) : "true");
        boolean cumulative = Boolean.parseBoolean(cumulativeValue);
        List<DemandeAchatDetailResponse> result = new java.util.ArrayList<>();
        for (var da : demandes.findAllByOrderByCreatedAtDesc()) {
            if (!"EN_VALIDATION".equals(da.getStatut().getCode()) || da.getDemandeurId().equals(actor.getId())) continue;
            Map<String, Object> target = activeLevels.stream()
                .filter(level -> level.get("montant_max") == null || da.getMontantEstime().compareTo((BigDecimal) level.get("montant_max")) <= 0)
                .findFirst().orElse(null);
            if (target == null) continue;
            int targetOrder = ((Number) target.get("ordre")).intValue();
            List<Map<String, Object>> required = cumulative
                ? activeLevels.stream().filter(level -> ((Number) level.get("ordre")).intValue() <= targetOrder).toList()
                : List.of(target);
            Map<String, Object> next = required.stream()
                .filter(level -> !hasApprovedLevel(da.getId(), String.valueOf(level.get("code"))))
                .findFirst().orElse(null);
            if (next != null && hasRole(actor, String.valueOf(next.get("role_code")))) result.add(detail(da.getId()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public DemandeAchatDetailResponse detail(Integer id) {
        var da = demandes.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Demande d'achat introuvable."));
        var rows = lignes.findByDemandeAchatIdOrderByIdAsc(da.getId());
        Map<Integer, ArticleEntity> articleMap = articles.findAllById(rows.stream().map(LigneDemandeAchatEntity::getArticleId).toList())
            .stream().collect(Collectors.toMap(ArticleEntity::getId, a -> a));
        var ligneResponses = rows.stream().map(l -> {
            var art = articleMap.get(l.getArticleId());
            return new DemandeAchatDetailResponse.LigneResponse(l.getId(), l.getArticleId(),
                art != null ? art.getLibelle() : ("Article #" + l.getArticleId()),
                art != null ? art.getUnite() : "UNITE",
                l.getQuantite(), l.getPrixEstime(), l.getMotif());
        }).toList();
        return new DemandeAchatDetailResponse(da.getId(), da.getNumero(), da.getDemandeurId(), da.getDateSouhaitee(),
            da.getCentreCout(), da.getJustification(), da.getPriorite(), da.getTypeBesoin(),
            da.getStatut().getCode(), da.getStatut().getLibelle(), da.getMontantEstime(), da.isBudgetConfirme(),
            da.getCreatedAt(), da.getSubmittedAt(), ligneResponses);
    }

    @Transactional
    public DemandeAchatDetailResponse creer(Integer demandeurId, CreateDemandeAchatRequest request) {
        return creer(demandeurId, null, request);
    }

    @Transactional
    public DemandeAchatDetailResponse creer(Integer demandeurId, AuthUserPrincipal actor, CreateDemandeAchatRequest request) {
        StatutDemandeAchatEntity statutBrouillon = statuts.findByCode("BROUILLON")
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Statut BROUILLON manquant (charger le schéma SQL)."));
        validateLignes(request);
        if (request.departementId() != null) {
            Integer departmentCount = jdbc.queryForObject("SELECT COUNT(*) FROM departements WHERE id = ? AND actif = TRUE", Integer.class, request.departementId());
            if (departmentCount == null || departmentCount == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Département introuvable ou inactif.");
        }
        if (!List.of("MP", "HORS_MP").contains(request.typeBesoin().trim().toUpperCase())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le type de besoin doit être MP ou HORS_MP.");
        }
        if ("MP".equalsIgnoreCase(request.typeBesoin()) && (actor == null || !hasRole(actor, "ACHETEUR"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Une demande de matière première doit être créée par le service achat.");
        }
        OffsetDateTime now = HrTime.now();
        String numero = genererNumero();
        BigDecimal montant = request.lignes().stream()
            .map(l -> l.prixEstime().multiply(l.quantite()))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        DemandeAchatEntity da = new DemandeAchatEntity(numero, demandeurId, request.departementId(), request.dateSouhaitee(),
            request.centreCout(), request.justification().trim(), request.priorite().trim().toUpperCase(),
            request.typeBesoin().trim().toUpperCase(), statutBrouillon, montant, now);
        da = demandes.save(da);
        Integer daId = da.getId();
        for (var l : request.lignes()) {
            lignes.save(new LigneDemandeAchatEntity(daId, l.articleId(), l.quantite(), l.prixEstime(), l.motif()));
        }
        if (actor != null) audit(actor, "DEMANDE_ACHAT_CREEE", daId, "Création de " + numero + " en brouillon");
        return detail(daId);
    }

    @Transactional
    public DemandeAchatDetailResponse soumettre(Integer actorId, Integer demandeId) {
        return soumettre(actorId, demandeId, null);
    }

    @Transactional
    public DemandeAchatDetailResponse soumettre(Integer actorId, Integer demandeId, AuthUserPrincipal actor) {
        var da = demandes.findById(demandeId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Demande d'achat introuvable."));
        if (!da.getDemandeurId().equals(actorId) && (actor == null || (!hasRole(actor, "ACHETEUR") && !hasRole(actor, "ADMIN")))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seul le demandeur peut soumettre sa demande.");
        }
        if (!"BROUILLON".equals(da.getStatut().getCode())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seule une demande en brouillon peut être soumise.");
        }
        StatutDemandeAchatEntity soumise = statuts.findByCode("EN_VALIDATION")
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Statut EN_VALIDATION manquant."));
        da.setStatut(soumise);
        da.setSubmittedAt(HrTime.now());
        da.setUpdatedAt(HrTime.now());
        demandes.save(da);
        if (actor != null) audit(actor, "DEMANDE_ACHAT_SOUMISE", demandeId, "Soumission au circuit de validation");
        return detail(da.getId());
    }

    @Transactional
    public DemandeAchatDetailResponse decider(Integer demandeId, AuthUserPrincipal actor, DecisionDemandeAchatRequest request) {
        var da = demandes.findById(demandeId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Demande d'achat introuvable."));
        if (!"EN_VALIDATION".equals(da.getStatut().getCode())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La demande n’est pas dans le circuit de validation.");
        }
        if (da.getDemandeurId().equals(actor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Le créateur ne peut pas approuver ou rejeter sa propre demande.");
        }

        List<Map<String, Object>> activeLevels = jdbc.queryForList("""
            SELECT code, montant_max, role_code, ordre FROM niveaux_validation
            WHERE actif = TRUE ORDER BY ordre
            """);
        Map<String, Object> target = activeLevels.stream()
            .filter(level -> level.get("montant_max") == null || da.getMontantEstime().compareTo((BigDecimal) level.get("montant_max")) <= 0)
            .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Aucun niveau actif ne couvre ce montant."));
        String cumulativeValue = jdbc.query("SELECT valeur FROM parametres_systeme WHERE cle = 'VALIDATION_DA_CUMULATIVE'",
            rs -> rs.next() ? rs.getString(1) : "true");
        int targetOrder = ((Number) target.get("ordre")).intValue();
        List<Map<String, Object>> requiredLevels = Boolean.parseBoolean(cumulativeValue)
            ? activeLevels.stream().filter(level -> ((Number) level.get("ordre")).intValue() <= targetOrder).toList()
            : List.of(target);
        Map<String, Object> nextLevel = requiredLevels.stream().filter(level -> !hasApprovedLevel(demandeId, String.valueOf(level.get("code"))))
            .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Tous les niveaux requis ont déjà statué."));
        String levelCode = String.valueOf(nextLevel.get("code"));
        String expectedRole = String.valueOf(nextLevel.get("role_code"));
        if (!hasRole(actor, expectedRole)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Votre rôle ne correspond pas au niveau " + levelCode + ".");

        jdbc.update("""
            INSERT INTO approbations_demande_achat
              (demande_achat_id, niveau_code, approbateur_id, decision, commentaire)
            VALUES (?, ?, ?, ?, ?)
            """, demandeId, levelCode, actor.getId(), request.decision(), request.commentaire().trim());
        if ("REJETE".equals(request.decision())) {
            da.setStatut(statuts.findByCode("REJETEE").orElseThrow());
        } else if (requiredLevels.stream().allMatch(level -> hasApprovedLevel(demandeId, String.valueOf(level.get("code"))))) {
            da.setStatut(statuts.findByCode("APPROUVEE").orElseThrow());
        }
        da.setUpdatedAt(HrTime.now());
        demandes.save(da);
        audit(actor, "DEMANDE_ACHAT_DECISION_" + request.decision(), demandeId, levelCode + " — " + request.commentaire().trim());
        return detail(demandeId);
    }

    @Transactional
    public Map<String, Object> servirDepuisStock(Integer demandeId, AuthUserPrincipal actor) {
        if (!hasRole(actor, "ACHETEUR") && !hasRole(actor, "MAGASINIER") && !hasRole(actor, "ADMIN"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rôle achat ou magasin requis.");
        var da = demandes.findById(demandeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Demande introuvable."));
        if (!"APPROUVEE".equals(da.getStatut().getCode())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Seule une demande approuvée peut être servie depuis le stock.");
        var requestLines = lignes.findByDemandeAchatIdOrderByIdAsc(demandeId);
        if (requestLines.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "La demande ne contient aucune ligne.");
        Map<Integer, BigDecimal> requestedByArticle = new TreeMap<>();
        requestLines.forEach(line -> requestedByArticle.merge(line.getArticleId(), line.getQuantite(), BigDecimal::add));
        for (var entry : requestedByArticle.entrySet()) {
            BigDecimal available = jdbc.queryForObject("SELECT stock_disponible FROM articles WHERE id=? FOR UPDATE", BigDecimal.class, entry.getKey());
            BigDecimal reserved = jdbc.queryForObject("""
                SELECT COALESCE(SUM(lcc.quantite_reservee-lcc.quantite_livree),0)
                FROM lignes_commande_client lcc JOIN commandes_client cc ON cc.id=lcc.commande_client_id
                WHERE lcc.article_id=? AND cc.statut IN ('RESERVEE','LIVREE_PARTIEL')""", BigDecimal.class, entry.getKey());
            if (available == null || available.subtract(reserved == null ? BigDecimal.ZERO : reserved).compareTo(entry.getValue()) < 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock insuffisant pour l'article #" + entry.getKey() + "; poursuivre la consultation fournisseur.");
        }
        for (var line : requestLines) {
            jdbc.update("UPDATE articles SET stock_disponible=stock_disponible-? WHERE id=?", line.getQuantite(), line.getArticleId());
            jdbc.update("INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,document_id,motif,created_by,created_at) VALUES (?,'SORTIE',?,'OUT','DEMANDE_ACHAT',?,'Distribution de stock après approbation de la DA',?,NOW())",
                    line.getArticleId(), line.getQuantite(), demandeId, actor.getId());
        }
        jdbc.update("UPDATE demandes_achat SET statut_id=(SELECT id FROM statuts_demande_achat WHERE code='CLOTUREE'), updated_at=NOW() WHERE id=?", demandeId);
        audit.log(actor.getId(), "DEMANDE_SERVIE_STOCK", "DEMANDE_ACHAT", demandeId, "Sorties de stock appliquées après approbation");
        return Map.of("ok", true, "statut", "CLOTUREE");
    }


    private void validateLignes(CreateDemandeAchatRequest request) {
        for (var l : request.lignes()) {
            articles.findById(l.articleId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Article introuvable: " + l.articleId()));
        }
    }

    private String genererNumero() {
        String stamp = HrTime.localNow().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        return "DA-" + stamp;
    }

    private DemandeAchatSummaryResponse toSummary(DemandeAchatEntity da) {
        return new DemandeAchatSummaryResponse(da.getId(), da.getNumero(), da.getDateSouhaitee(), da.getPriorite(),
            da.getTypeBesoin(), da.getStatut().getCode(), da.getStatut().getLibelle(), da.getMontantEstime(), da.getCreatedAt());
    }

    private boolean hasApprovedLevel(Integer demandeId, String niveauCode) {
        Integer count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM approbations_demande_achat WHERE demande_achat_id=? AND niveau_code=? AND decision='APPROUVE'",
            Integer.class, demandeId, niveauCode);
        return count != null && count > 0;
    }

    private static boolean hasRole(AuthUserPrincipal actor, String roleCode) {
        return actor != null && actor.getRoles().stream().anyMatch(role -> role.equalsIgnoreCase(roleCode));
    }

    private void audit(AuthUserPrincipal actor, String action, Integer documentId, String details) {
        audit.log(actor == null ? null : actor.getId(), action, "DEMANDE_ACHAT", documentId, details);
    }
}
