package com.achat.backend.modules.stock.service;

import com.achat.backend.modules.achat.service.AuditService;
import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class StockService {
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    public StockService(JdbcTemplate jdbc, AuditService audit) { this.jdbc = jdbc; this.audit = audit; }

    public List<Map<String, Object>> articles() {
        return jdbc.queryForList("""
            SELECT id, sku, libelle, unite, stock_disponible, stock_quarantaine,
                   surplus_reception_autorise, seuil_alerte
            FROM articles WHERE actif = TRUE ORDER BY libelle""");
    }

    public List<Map<String, Object>> mouvements(Integer articleId) {
        String base = """
                SELECT m.id, m.article_id, a.libelle AS article, m.type_mouvement,
                       m.quantite, m.sens, m.document_type, m.document_id, m.motif, m.created_at, u.username AS auteur
                FROM mouvements_stock m JOIN articles a ON a.id=m.article_id
                LEFT JOIN users u ON u.id = m.created_by """;
        if (articleId == null) {
            return jdbc.queryForList(base + " ORDER BY m.created_at DESC LIMIT 200");
        }
        return jdbc.queryForList(base + " WHERE m.article_id=? ORDER BY m.created_at DESC LIMIT 200", articleId);
    }

    @Transactional
    public Map<String, Object> creerMouvement(AuthUserPrincipal actor, Map<String, Object> body) {
        requireRole(actor, "MAGASINIER", "ADMIN", "ACHETEUR");
        Integer articleId = toInt(body.get("articleId"));
        String type = String.valueOf(body.get("typeMouvement")).toUpperCase();
        BigDecimal qte = toBig(body.get("quantite"));
        String sens = String.valueOf(body.getOrDefault("sens", "OUT")).toUpperCase();
        String motif = (String) body.getOrDefault("motif", "");
        String documentType = body.get("documentType") == null ? "" : String.valueOf(body.get("documentType")).trim().toUpperCase();
        Integer documentId = toInt(body.get("documentId"));
        if (qte.compareTo(BigDecimal.ZERO) <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantité invalide.");
        if (!List.of("IN", "OUT").contains(sens)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sens de mouvement invalide.");
        // Réceptions et transferts ont des workflows dédiés qui garantissent la
        // liaison au BC et déplacent correctement le stock entre emplacements.
        if (!List.of("SORTIE","RETOUR","REBUT","AJUSTEMENT").contains(type))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type de mouvement invalide.");
        if (motif == null || motif.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le motif du mouvement est obligatoire.");
        if (documentType.isBlank() || documentId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le document d'origine est obligatoire pour un mouvement de stock.");
        if (("SORTIE".equals(type) || "RETOUR".equals(type) || "REBUT".equals(type)) && !"OUT".equals(sens))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ce type de mouvement doit sortir du stock.");

        BigDecimal dispo = jdbc.queryForObject("SELECT stock_disponible FROM articles WHERE id=? FOR UPDATE", BigDecimal.class, articleId);
        if (dispo == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Article introuvable.");

        if ("OUT".equals(sens)) {
            if (dispo.compareTo(qte) < 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock disponible insuffisant.");
            jdbc.update("UPDATE articles SET stock_disponible = stock_disponible - ? WHERE id=?", qte, articleId);
        } else {
            // IN
            if (!"AJUSTEMENT".equals(type)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Seul un ajustement peut augmenter le stock via un mouvement manuel.");
            jdbc.update("UPDATE articles SET stock_disponible = stock_disponible + ? WHERE id=?", qte, articleId);
        }
        jdbc.update("""
            INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,document_id,motif,created_by,created_at)
            VALUES (?,?,?,?, ?, ?, ?, ?, NOW())""", articleId, type, qte, sens, documentType, documentId, motif, actor.getId());
        audit.log(actor.getId(), "STOCK_MOUVEMENT", "ARTICLE", articleId, type + " " + sens + " " + qte + " - " + motif);
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> transfererQuarantaine(AuthUserPrincipal actor, Integer articleId, BigDecimal quantite, String sens) {
        requireRole(actor, "MAGASINIER", "ADMIN", "QUALITE");
        if (quantite == null || quantite.compareTo(BigDecimal.ZERO) <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantité invalide.");
        if (!List.of("VERS_DISPO", "VERS_QUARANTAINE").contains(sens.toUpperCase()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sens de transfert quarantaine invalide.");
        Map<String, Object> stocks = jdbc.queryForMap("SELECT stock_disponible, stock_quarantaine FROM articles WHERE id=? FOR UPDATE", articleId);
        BigDecimal dispo = (BigDecimal) stocks.get("stock_disponible");
        BigDecimal quar = (BigDecimal) stocks.get("stock_quarantaine");
        if (dispo == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Article introuvable.");
        if ("VERS_DISPO".equalsIgnoreCase(sens)) {
            if (quar.compareTo(quantite) < 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock quarantaine insuffisant.");
            jdbc.update("UPDATE articles SET stock_quarantaine = stock_quarantaine - ?, stock_disponible = stock_disponible + ? WHERE id=?", quantite, quantite, articleId);
            jdbc.update("INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,motif,created_by,created_at) VALUES (?,'TRANSFERT',?,'IN','QUARANTAINE','Libération quarantaine -> disponible',?,NOW())",
                    articleId, quantite, actor.getId());
        } else {
            if (dispo.compareTo(quantite) < 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock disponible insuffisant.");
            jdbc.update("UPDATE articles SET stock_disponible = stock_disponible - ?, stock_quarantaine = stock_quarantaine + ? WHERE id=?", quantite, quantite, articleId);
            jdbc.update("INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,motif,created_by,created_at) VALUES (?,'TRANSFERT',?,'OUT','QUARANTAINE','Mise en quarantaine',?,NOW())",
                    articleId, quantite, actor.getId());
        }
        audit.log(actor.getId(), "STOCK_QUARANTAINE", "ARTICLE", articleId, sens + " " + quantite);
        return Map.of("ok", true);
    }

    public List<Map<String, Object>> inventaires() {
        return jdbc.queryForList("SELECT id, numero, date_inventaire AS \"dateInventaire\", statut, created_at AS \"createdAt\" FROM inventaires ORDER BY created_at DESC");
    }

    public List<Map<String, Object>> lignesInventaire(Integer inventaireId) {
        return jdbc.queryForList("""
            SELECT li.id, li.article_id AS "articleId", a.libelle AS article, a.sku, li.stock_theorique AS "stockTheorique",
                   li.stock_compte AS "stockCompte", li.ecart, li.mettre_en_quarantaine AS "mettreEnQuarantaine"
            FROM lignes_inventaire li JOIN articles a ON a.id=li.article_id WHERE li.inventaire_id=? ORDER BY a.libelle""", inventaireId);
    }

    @Transactional
    public Map<String, Object> creerInventaire(AuthUserPrincipal actor) {
        requireRole(actor, "MAGASINIER", "ADMIN", "INVENTORISTE");
        String numero = "INV-" + java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(java.time.LocalDateTime.now());
        Integer id = jdbc.queryForObject("INSERT INTO inventaires(numero,date_inventaire,statut,created_by,created_at) VALUES (?,?, 'BROUILLON', ?, NOW()) RETURNING id",
                Integer.class, numero, LocalDate.now(), actor.getId());
        List<Map<String, Object>> arts = articles();
        for (var a : arts) {
            BigDecimal theo = ((BigDecimal) a.get("stock_disponible")).add((BigDecimal) a.get("stock_quarantaine"));
            jdbc.update("INSERT INTO lignes_inventaire(inventaire_id,article_id,stock_theorique,stock_compte,ecart,mettre_en_quarantaine) VALUES (?,?,?,?,0,false)",
                    id, a.get("id"), theo, theo);
        }
        audit.log(actor.getId(), "INVENTAIRE_CREE", "INVENTAIRE", id, numero);
        return Map.of("id", id, "numero", numero);
    }

    @Transactional
    public Map<String, Object> enregistrerComptage(AuthUserPrincipal actor, Integer inventaireId, List<Map<String, Object>> lignes) {
        requireRole(actor, "MAGASINIER", "ADMIN", "INVENTORISTE");
        String statut = jdbc.query("SELECT statut FROM inventaires WHERE id=?", rs -> rs.next() ? rs.getString(1) : null, inventaireId);
        if (!"BROUILLON".equals(statut)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Le comptage ne peut être modifié que sur un inventaire brouillon.");
        for (var l : lignes) {
            Integer ligneId = toInt(l.get("id"));
            BigDecimal compte = toBig(l.get("stockCompte"));
            if (compte.compareTo(BigDecimal.ZERO) < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Un comptage ne peut pas être négatif.");
            boolean quar = Boolean.TRUE.equals(l.get("mettreEnQuarantaine"));
            int updated = jdbc.update("UPDATE lignes_inventaire SET stock_compte=?, ecart = ? - stock_theorique, mettre_en_quarantaine=? WHERE id=? AND inventaire_id=?",
                    compte, compte, quar, ligneId, inventaireId);
            if (updated == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ligne d'inventaire introuvable.");
        }
        audit.log(actor.getId(), "INVENTAIRE_COMPTAGE", "INVENTAIRE", inventaireId, "Comptage physique enregistré par " + actor.getUsername());
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> validerInventaire(AuthUserPrincipal actor, Integer inventaireId) {
        requireRole(actor, "RESPONSABLE", "FINANCE", "DIRECTION", "ADMIN");
        Map<String, Object> inventory = jdbc.queryForMap("SELECT statut, created_by FROM inventaires WHERE id=? FOR UPDATE", inventaireId);
        String statut = String.valueOf(inventory.get("statut"));
        if (statut == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventaire introuvable.");
        if ("VALIDE".equals(statut)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Inventaire déjà validé.");
        if (Objects.equals(toInt(inventory.get("created_by")), actor.getId())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Le créateur ne peut pas approuver son inventaire.");
        if (!"A_APPROUVER".equals(statut)) throw new ResponseStatusException(HttpStatus.CONFLICT, "L'inventaire doit être soumis avant approbation.");
        List<Map<String, Object>> lignes = lignesInventaire(inventaireId);
        for (var l : lignes) {
            BigDecimal ecart = (BigDecimal) l.get("ecart");
            if (ecart == null || ecart.compareTo(BigDecimal.ZERO) == 0) continue;
            Integer articleId = (Integer) l.get("articleId");
            boolean toQuar = Boolean.TRUE.equals(l.get("mettreEnQuarantaine"));
            if (ecart.compareTo(BigDecimal.ZERO) > 0) {
                // surplus found
                if (toQuar) jdbc.update("UPDATE articles SET stock_quarantaine = stock_quarantaine + ? WHERE id=?", ecart, articleId);
                else jdbc.update("UPDATE articles SET stock_disponible = stock_disponible + ? WHERE id=?", ecart, articleId);
                jdbc.update("INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,document_id,motif,created_by,created_at) VALUES (?,'AJUSTEMENT',?,'IN','INVENTAIRE',?,'Écart inventaire positif',?,NOW())",
                        articleId, ecart, inventaireId, actor.getId());
            } else {
                BigDecimal abs = ecart.abs();
                Map<String, Object> stocks = jdbc.queryForMap("SELECT stock_disponible, stock_quarantaine FROM articles WHERE id=? FOR UPDATE", articleId);
                BigDecimal available = (BigDecimal) stocks.get("stock_disponible");
                BigDecimal quarantine = (BigDecimal) stocks.get("stock_quarantaine");
                if (available.add(quarantine).compareTo(abs) < 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "L'écart d'inventaire dépasse le stock actuel pour l'article #" + articleId);
                BigDecimal fromSelected = toQuar ? quarantine.min(abs) : available.min(abs);
                BigDecimal remainder = abs.subtract(fromSelected);
                if (fromSelected.compareTo(BigDecimal.ZERO) > 0) {
                    String column = toQuar ? "stock_quarantaine" : "stock_disponible";
                    jdbc.update("UPDATE articles SET " + column + "=" + column + "-? WHERE id=?", fromSelected, articleId);
                    jdbc.update("INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,document_id,motif,created_by,created_at) VALUES (?,'AJUSTEMENT',?,'OUT','INVENTAIRE',?,'Écart inventaire négatif',?,NOW())",
                            articleId, fromSelected, inventaireId, actor.getId());
                }
                if (remainder.compareTo(BigDecimal.ZERO) > 0) {
                    String otherColumn = toQuar ? "stock_disponible" : "stock_quarantaine";
                    jdbc.update("UPDATE articles SET " + otherColumn + "=" + otherColumn + "-? WHERE id=?", remainder, articleId);
                    jdbc.update("INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,document_id,motif,created_by,created_at) VALUES (?,'AJUSTEMENT',?,'OUT','INVENTAIRE',?,'Écart inventaire négatif',?,NOW())",
                            articleId, remainder, inventaireId, actor.getId());
                }
            }
        }
        jdbc.update("UPDATE inventaires SET statut='VALIDE', validated_by=?, validated_at=NOW() WHERE id=?", actor.getId(), inventaireId);
        audit.log(actor.getId(), "INVENTAIRE_VALIDE", "INVENTAIRE", inventaireId, "Validation inventaire et application des écarts");
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> soumettreInventaire(AuthUserPrincipal actor, Integer inventaireId) {
        requireRole(actor, "MAGASINIER", "ADMIN", "INVENTORISTE");
        int changed = jdbc.update("UPDATE inventaires SET statut='A_APPROUVER' WHERE id=? AND statut='BROUILLON'", inventaireId);
        if (changed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Seul un inventaire brouillon peut être soumis.");
        audit.log(actor.getId(), "INVENTAIRE_SOUMIS", "INVENTAIRE", inventaireId, "Soumis pour approbation indépendante");
        return Map.of("ok", true);
    }

    private void requireRole(AuthUserPrincipal actor, String... roles) {
        for (String r : roles) if (actor.getRoles().stream().anyMatch(x -> x.equalsIgnoreCase(r))) return;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rôle requis: " + String.join("/", roles));
    }
    private Integer toInt(Object o) { return o == null ? null : Integer.valueOf(String.valueOf(o)); }
    private BigDecimal toBig(Object o) { return o == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(o)); }
}
