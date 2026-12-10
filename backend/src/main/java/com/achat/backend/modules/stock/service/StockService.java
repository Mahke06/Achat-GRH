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
        if (qte.compareTo(BigDecimal.ZERO) <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantité invalide.");
        if (!List.of("SORTIE","TRANSFERT","RETOUR","REBUT","AJUSTEMENT","RECEPTION").contains(type))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type de mouvement invalide.");

        BigDecimal dispo = jdbc.queryForObject("SELECT stock_disponible FROM articles WHERE id=?", BigDecimal.class, articleId);
        BigDecimal quar = jdbc.queryForObject("SELECT stock_quarantaine FROM articles WHERE id=?", BigDecimal.class, articleId);
        if (dispo == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Article introuvable.");

        if ("OUT".equals(sens)) {
            if (dispo.compareTo(qte) < 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock disponible insuffisant.");
            jdbc.update("UPDATE articles SET stock_disponible = stock_disponible - ? WHERE id=?", qte, articleId);
        } else {
            // IN
            if ("RETOUR".equals(type) || "AJUSTEMENT".equals(type) || "RECEPTION".equals(type)) {
                jdbc.update("UPDATE articles SET stock_disponible = stock_disponible + ? WHERE id=?", qte, articleId);
            } else {
                jdbc.update("UPDATE articles SET stock_disponible = stock_disponible + ? WHERE id=?", qte, articleId);
            }
        }
        jdbc.update("""
            INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,document_id,motif,created_by,created_at)
            VALUES (?,?,?,?, 'MANUEL', NULL, ?, ?, NOW())""", articleId, type, qte, sens, motif, actor.getId());
        audit.log(actor.getId(), "STOCK_MOUVEMENT", "ARTICLE", articleId, type + " " + sens + " " + qte + " - " + motif);
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> transfererQuarantaine(AuthUserPrincipal actor, Integer articleId, BigDecimal quantite, String sens) {
        requireRole(actor, "MAGASINIER", "ADMIN", "QUALITE");
        if (quantite == null || quantite.compareTo(BigDecimal.ZERO) <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantité invalide.");
        BigDecimal dispo = jdbc.queryForObject("SELECT stock_disponible FROM articles WHERE id=?", BigDecimal.class, articleId);
        BigDecimal quar = jdbc.queryForObject("SELECT stock_quarantaine FROM articles WHERE id=?", BigDecimal.class, articleId);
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
            BigDecimal theo = (BigDecimal) a.get("stockDisponible");
            jdbc.update("INSERT INTO lignes_inventaire(inventaire_id,article_id,stock_theorique,stock_compte,ecart,mettre_en_quarantaine) VALUES (?,?,?,?,0,false)",
                    id, a.get("id"), theo, theo);
        }
        audit.log(actor.getId(), "INVENTAIRE_CREE", "INVENTAIRE", id, numero);
        return Map.of("id", id, "numero", numero);
    }

    @Transactional
    public Map<String, Object> enregistrerComptage(AuthUserPrincipal actor, Integer inventaireId, List<Map<String, Object>> lignes) {
        requireRole(actor, "MAGASINIER", "ADMIN", "INVENTORISTE");
        for (var l : lignes) {
            Integer ligneId = toInt(l.get("id"));
            BigDecimal compte = toBig(l.get("stockCompte"));
            boolean quar = Boolean.TRUE.equals(l.get("mettreEnQuarantaine"));
            jdbc.update("UPDATE lignes_inventaire SET stock_compte=?, ecart = ? - stock_theorique, mettre_en_quarantaine=? WHERE id=? AND inventaire_id=?",
                    compte, compte, quar, ligneId, inventaireId);
        }
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> validerInventaire(AuthUserPrincipal actor, Integer inventaireId) {
        requireRole(actor, "MAGASINIER", "ADMIN");
        String statut = jdbc.queryForObject("SELECT statut FROM inventaires WHERE id=?", String.class, inventaireId);
        if (statut == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventaire introuvable.");
        if ("VALIDE".equals(statut)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Inventaire déjà validé.");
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
                if (toQuar) {
                    jdbc.update("UPDATE articles SET stock_quarantaine = GREATEST(0, stock_quarantaine - ?) WHERE id=?", abs, articleId);
                } else {
                    jdbc.update("UPDATE articles SET stock_disponible = GREATEST(0, stock_disponible - ?) WHERE id=?", abs, articleId);
                }
                jdbc.update("INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,document_id,motif,created_by,created_at) VALUES (?,'AJUSTEMENT',?,'OUT','INVENTAIRE',?,'Écart inventaire négatif',?,NOW())",
                        articleId, abs, inventaireId, actor.getId());
            }
        }
        jdbc.update("UPDATE inventaires SET statut='VALIDE', validated_by=?, validated_at=NOW() WHERE id=?", actor.getId(), inventaireId);
        audit.log(actor.getId(), "INVENTAIRE_VALIDE", "INVENTAIRE", inventaireId, "Validation inventaire et application des écarts");
        return Map.of("ok", true);
    }

    private void requireRole(AuthUserPrincipal actor, String... roles) {
        for (String r : roles) if (actor.getRoles().stream().anyMatch(x -> x.equalsIgnoreCase(r))) return;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rôle requis: " + String.join("/", roles));
    }
    private Integer toInt(Object o) { return o == null ? null : Integer.valueOf(String.valueOf(o)); }
    private BigDecimal toBig(Object o) { return o == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(o)); }
}
