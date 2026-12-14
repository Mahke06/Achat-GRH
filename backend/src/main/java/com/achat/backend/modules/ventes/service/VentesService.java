package com.achat.backend.modules.ventes.service;

import com.achat.backend.modules.achat.service.AuditService;
import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class VentesService {
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    public VentesService(JdbcTemplate jdbc, AuditService audit) { this.jdbc = jdbc; this.audit = audit; }

    private String num(String prefix) { return prefix + "-" + java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")); }
    private void requireRole(AuthUserPrincipal actor, String... roles) {
        for (String r : roles) if (actor.getRoles().stream().anyMatch(x -> x.equalsIgnoreCase(r))) return;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rôle requis: " + String.join("/", roles));
    }
    private BigDecimal bd(Object o){ return o==null?BigDecimal.ZERO:new BigDecimal(String.valueOf(o)); }
    private Integer toInt(Object o){ return o==null?null:Integer.valueOf(String.valueOf(o)); }

    public List<Map<String,Object>> clients(){ return jdbc.queryForList("SELECT id, code, nom, email, telephone FROM clients WHERE actif=true ORDER BY nom"); }
    @Transactional
    public Map<String,Object> creerClient(AuthUserPrincipal actor, Map<String,Object> b){
        requireRole(actor,"VENDEUR","ADMIN");
        Integer id = jdbc.queryForObject("INSERT INTO clients(code,nom,email,telephone,adresse,actif) VALUES (?,?,?,?,?,true) RETURNING id",
                Integer.class, b.get("code"), b.get("nom"), b.get("email"), b.get("telephone"), b.get("adresse"));
        return Map.of("id", id);
    }

    public List<Map<String,Object>> devis(){
        return jdbc.queryForList("""
            SELECT d.id, d.numero, c.nom AS client_nom, d.date_devis, d.statut, d.montant_total
            FROM devis_clients d JOIN clients c ON c.id=d.client_id ORDER BY d.created_at DESC""");
    }
    public List<Map<String,Object>> lignesDevis(Integer id){
        return jdbc.queryForList("""
            SELECT l.id, l.article_id AS "articleId", a.libelle AS article, l.quantite, l.prix_unitaire AS "prixUnitaire"
            FROM lignes_devis_client l JOIN articles a ON a.id=l.article_id WHERE l.devis_id=?""", id);
    }
    @Transactional
    public Map<String,Object> creerDevis(AuthUserPrincipal actor, Map<String,Object> b){
        requireRole(actor,"VENDEUR","ADMIN");
        Integer clientId = toInt(b.get("clientId"));
        Integer activeClient = jdbc.queryForObject("SELECT COUNT(*) FROM clients WHERE id=? AND actif=true", Integer.class, clientId);
        if (activeClient == null || activeClient == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Client introuvable ou inactif.");
        @SuppressWarnings("unchecked") List<Map<String,Object>> lignes = (List<Map<String,Object>>) b.getOrDefault("lignes", List.of());
        if (lignes.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lignes requises.");
        BigDecimal total = BigDecimal.ZERO;
        for (var l: lignes) {
            BigDecimal quantity = bd(l.get("quantite"));
            BigDecimal unitPrice = bd(l.get("prixUnitaire"));
            Integer activeArticle = jdbc.queryForObject("SELECT COUNT(*) FROM articles WHERE id=? AND actif=true", Integer.class, toInt(l.get("articleId")));
            if (quantity.compareTo(BigDecimal.ZERO) <= 0 || unitPrice.compareTo(BigDecimal.ZERO) < 0 || activeArticle == null || activeArticle == 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Article, quantité ou prix du devis invalide.");
            total = total.add(quantity.multiply(unitPrice));
        }
        String numero = num("DEV");
        Integer id = jdbc.queryForObject("INSERT INTO devis_clients(numero,client_id,date_devis,statut,montant_total,created_at) VALUES (?,?,?, 'BROUILLON', ?, NOW()) RETURNING id",
                Integer.class, numero, clientId, LocalDate.now(), total);
        for (var l: lignes) jdbc.update("INSERT INTO lignes_devis_client(devis_id,article_id,quantite,prix_unitaire) VALUES (?,?,?,?)", id, toInt(l.get("articleId")), bd(l.get("quantite")), bd(l.get("prixUnitaire")));
        audit.log(actor.getId(),"DEVIS_CREE","DEVIS",id,numero);
        return Map.of("id", id, "numero", numero);
    }
    @Transactional
    public Map<String,Object> statutDevis(AuthUserPrincipal actor, Integer id, String statut){
        requireRole(actor,"VENDEUR","ADMIN");
        if (!List.of("ENVOYE","ACCEPTE","REFUSE").contains(statut)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Statut invalide.");
        Map<String,Object> devis = jdbc.queryForMap("SELECT statut FROM devis_clients WHERE id=? FOR UPDATE", id);
        String current = String.valueOf(devis.get("statut"));
        if (!("BROUILLON".equals(current) && "ENVOYE".equals(statut))
                && !("ENVOYE".equals(current) && List.of("ACCEPTE","REFUSE").contains(statut)))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Transition de devis invalide.");
        jdbc.update("UPDATE devis_clients SET statut=? WHERE id=?", statut, id);
        audit.log(actor.getId(),"DEVIS_"+statut,"DEVIS",id,"Transition "+current+" -> "+statut);
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String,Object> accepterEtReserver(AuthUserPrincipal actor, Integer devisId) {
        requireRole(actor,"VENDEUR","ADMIN");
        statutDevis(actor, devisId, "ACCEPTE");
        Map<String,Object> command = creerCommandeDepuisDevis(actor, devisId);
        Integer commandeId = ((Number) command.get("id")).intValue();
        reserver(actor, commandeId);
        return Map.of("ok", true, "commandeId", commandeId);
    }

    public List<Map<String,Object>> commandes(){
        return jdbc.queryForList("""
            SELECT cc.id, cc.numero, c.nom AS client_nom, cc.date_commande, cc.statut, cc.montant_total, cc.devis_id
            FROM commandes_client cc JOIN clients c ON c.id=cc.client_id ORDER BY cc.created_at DESC""");
    }

    public List<Map<String,Object>> lignesCommandes(){
        return jdbc.queryForList("""
            SELECT l.id, l.commande_client_id, l.article_id, a.libelle AS article, l.quantite, l.quantite_reservee, l.quantite_livree, l.prix_unitaire
            FROM lignes_commande_client l JOIN articles a ON a.id=l.article_id ORDER BY l.id""");
    }

    public List<Map<String,Object>> articlesDisponibles(){
        return jdbc.queryForList("SELECT id, sku, libelle, stock_disponible FROM articles WHERE actif=true ORDER BY libelle");
    }
    @Transactional
    public Map<String,Object> creerCommandeDepuisDevis(AuthUserPrincipal actor, Integer devisId){
        requireRole(actor,"VENDEUR","ADMIN");
        Map<String,Object> d = jdbc.queryForMap("SELECT * FROM devis_clients WHERE id=?", devisId);
        if (!"ACCEPTE".equals(d.get("statut"))) throw new ResponseStatusException(HttpStatus.CONFLICT,"Le devis doit être accepté.");
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM commandes_client WHERE devis_id=?", Integer.class, devisId);
        if (existing != null && existing > 0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Une commande existe déjà pour ce devis.");
        String numero = num("CC");
        Integer id = jdbc.queryForObject("INSERT INTO commandes_client(numero,client_id,devis_id,date_commande,statut,montant_total,created_at) VALUES (?,?,?,?, 'CONFIRMEE', ?, NOW()) RETURNING id",
                Integer.class, numero, d.get("client_id"), devisId, LocalDate.now(), d.get("montant_total"));
        List<Map<String,Object>> lignes = jdbc.queryForList("SELECT article_id, quantite, prix_unitaire FROM lignes_devis_client WHERE devis_id=?", devisId);
        for (var l: lignes) jdbc.update("INSERT INTO lignes_commande_client(commande_client_id,article_id,quantite,quantite_reservee,quantite_livree,prix_unitaire) VALUES (?,?,?,0,0,?)",
                id, l.get("article_id"), l.get("quantite"), l.get("prix_unitaire"));
        audit.log(actor.getId(),"COMMANDE_CLIENT_CREEE","COMMANDE_CLIENT",id,numero);
        return Map.of("id", id, "numero", numero);
    }

    @Transactional
    public Map<String,Object> reserver(AuthUserPrincipal actor, Integer commandeId){
        requireRole(actor,"VENDEUR","MAGASINIER","ADMIN");
        Map<String,Object> commande = jdbc.queryForMap("SELECT statut FROM commandes_client WHERE id=? FOR UPDATE", commandeId);
        if (!List.of("CONFIRMEE","RESERVEE").contains(String.valueOf(commande.get("statut"))))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Seule une commande confirmée peut être réservée.");
        List<Map<String,Object>> lignes = jdbc.queryForList("SELECT id, article_id, quantite, quantite_reservee FROM lignes_commande_client WHERE commande_client_id=?", commandeId);
        if (lignes.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,"La commande ne contient aucune ligne.");
        for (var l: lignes) {
            BigDecimal qte = (BigDecimal) l.get("quantite");
            BigDecimal deja = (BigDecimal) l.get("quantite_reservee");
            BigDecimal aReserver = qte.subtract(deja);
            if (aReserver.compareTo(BigDecimal.ZERO) <= 0) continue;
            BigDecimal dispo = jdbc.queryForObject("SELECT stock_disponible FROM articles WHERE id=? FOR UPDATE", BigDecimal.class, l.get("article_id"));
            BigDecimal reserveAutres = jdbc.queryForObject("""
                SELECT COALESCE(SUM(lcc.quantite_reservee-lcc.quantite_livree),0)
                FROM lignes_commande_client lcc JOIN commandes_client cc ON cc.id=lcc.commande_client_id
                WHERE lcc.article_id=? AND lcc.commande_client_id<>? AND cc.statut IN ('RESERVEE','LIVREE_PARTIEL')""",
                    BigDecimal.class, l.get("article_id"), commandeId);
            if (dispo == null || dispo.subtract(reserveAutres == null ? BigDecimal.ZERO : reserveAutres).compareTo(aReserver) < 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock insuffisant pour réserver l'article #" + l.get("article_id"));
            // Réservation logique (pas de sortie physique) : la sortie stock est faite à la livraison.
            jdbc.update("UPDATE lignes_commande_client SET quantite_reservee = quantite_reservee + ? WHERE id=?", aReserver, l.get("id"));
        }
        jdbc.update("UPDATE commandes_client SET statut='RESERVEE' WHERE id=?", commandeId);
        audit.log(actor.getId(),"COMMANDE_CLIENT_RESERVEE","COMMANDE_CLIENT",commandeId,"Réservation logique (sans mouvement de stock)");
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String,Object> livrer(AuthUserPrincipal actor, Integer commandeId, List<Map<String,Object>> lignes){
        requireRole(actor,"MAGASINIER","VENDEUR","ADMIN");
        if (lignes == null || lignes.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Au moins une ligne doit être livrée.");
        Map<String,Object> order = jdbc.queryForMap("SELECT statut FROM commandes_client WHERE id=? FOR UPDATE", commandeId);
        if (!List.of("RESERVEE","LIVREE_PARTIEL").contains(String.valueOf(order.get("statut"))))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"La commande doit avoir une réservation active pour être livrée.");
        String numero = num("BLV");
        Integer livId = jdbc.queryForObject("INSERT INTO livraisons_client(numero,commande_client_id,date_livraison,statut,created_at) VALUES (?,?,NOW(),'LIVREE',NOW()) RETURNING id",
                Integer.class, numero, commandeId);
        for (var l: lignes) {
            Integer lccId = toInt(l.get("ligneCommandeClientId"));
            Object q = l.get("quantiteLivree"); if (q==null) q = l.get("quantite"); BigDecimal qte = bd(q);
            Map<String,Object> lc = jdbc.queryForMap("SELECT * FROM lignes_commande_client WHERE id=? AND commande_client_id=? FOR UPDATE", lccId, commandeId);
            BigDecimal restante = ((BigDecimal)lc.get("quantite")).subtract((BigDecimal)lc.get("quantite_livree"));
            BigDecimal nonLivreeReservee = ((BigDecimal)lc.get("quantite_reservee")).subtract((BigDecimal)lc.get("quantite_livree"));
            if (qte.compareTo(BigDecimal.ZERO) <= 0 || qte.compareTo(restante) > 0 || qte.compareTo(nonLivreeReservee) > 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La quantité livrée doit être positive et couverte par la réservation.");
            // Sortie physique à la livraison (la réservation est logique)
            BigDecimal dispo = jdbc.queryForObject("SELECT stock_disponible FROM articles WHERE id=? FOR UPDATE", BigDecimal.class, lc.get("article_id"));
            if (dispo == null || dispo.compareTo(qte) < 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock disponible insuffisant pour livrer l'article #"+lc.get("article_id"));
            jdbc.update("UPDATE articles SET stock_disponible = stock_disponible - ? WHERE id=?", qte, lc.get("article_id"));
            jdbc.update("INSERT INTO lignes_livraison_client(livraison_id,ligne_commande_client_id,article_id,quantite_livree) VALUES (?,?,?,?)",
                    livId, lccId, lc.get("article_id"), qte);
            jdbc.update("UPDATE lignes_commande_client SET quantite_livree = quantite_livree + ? WHERE id=?", qte, lccId);
            jdbc.update("INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,document_type,document_id,motif,created_by,created_at) VALUES (?,'SORTIE',?,'OUT','LIVRAISON_CLIENT',?,'Livraison client',?,NOW())",
                    lc.get("article_id"), qte, livId, actor.getId());
        }
        Integer rest = jdbc.queryForObject("SELECT COUNT(*) FROM lignes_commande_client WHERE commande_client_id=? AND quantite_livree < quantite", Integer.class, commandeId);
        jdbc.update("UPDATE commandes_client SET statut=? WHERE id=?", (rest!=null && rest==0) ? "LIVREE" : "LIVREE_PARTIEL", commandeId);
        audit.log(actor.getId(),"LIVRAISON_CLIENTE","LIVRAISON_CLIENT",livId,numero);
        return Map.of("id", livId, "numero", numero);
    }

    public List<Map<String,Object>> factures(){
        return jdbc.queryForList("""
            SELECT f.id, f.numero_facture, cc.numero AS commande_numero, c.nom AS client_nom, f.date_facture, f.montant_total, f.statut,
                   (SELECT COALESCE(SUM(montant),0) FROM encaissements_client e WHERE e.facture_client_id=f.id) AS "dejaEncaisse"
            FROM factures_client f JOIN commandes_client cc ON cc.id=f.commande_client_id JOIN clients c ON c.id=cc.client_id ORDER BY f.date_facture DESC""");
    }
    @Transactional
    public Map<String,Object> facturer(AuthUserPrincipal actor, Integer commandeId){
        requireRole(actor,"VENDEUR","FINANCE","ADMIN");
        Map<String,Object> cc = jdbc.queryForMap("SELECT * FROM commandes_client WHERE id=? FOR UPDATE", commandeId);
        if (!"LIVREE".equals(cc.get("statut"))) throw new ResponseStatusException(HttpStatus.CONFLICT,"La commande doit être entièrement livrée avant facturation.");
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM factures_client WHERE commande_client_id=?", Integer.class, commandeId);
        if (existing != null && existing > 0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Cette commande est déjà facturée.");
        String numero = num("FC");
        Integer id = jdbc.queryForObject("INSERT INTO factures_client(numero_facture,commande_client_id,date_facture,montant_total,statut) VALUES (?,?,?, ?, 'EMISE') RETURNING id",
                Integer.class, numero, commandeId, LocalDate.now(), cc.get("montant_total"));
        jdbc.update("UPDATE commandes_client SET statut='FACTUREE' WHERE id=?", commandeId);
        audit.log(actor.getId(),"FACTURE_CLIENT","FACTURE_CLIENT",id,numero);
        return Map.of("id", id, "numero", numero);
    }
    @Transactional
    public Map<String,Object> encaisser(AuthUserPrincipal actor, Integer factureId, Map<String,Object> body){
        requireRole(actor,"FINANCE","ADMIN","VENDEUR");
        BigDecimal montant = bd(body.get("montant"));
        if (montant.compareTo(BigDecimal.ZERO) <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Montant invalide.");
        Map<String,Object> f = jdbc.queryForMap("SELECT * FROM factures_client WHERE id=? FOR UPDATE", factureId);
        BigDecimal deja = jdbc.queryForObject("SELECT COALESCE(SUM(montant),0) FROM encaissements_client WHERE facture_client_id=?", BigDecimal.class, factureId);
        BigDecimal reste = ((BigDecimal)f.get("montant_total")).subtract(deja);
        if (montant.compareTo(reste) > 0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Encaissement > reste à payer.");
        LocalDate d = body.get("dateEncaissement") != null ? LocalDate.parse(String.valueOf(body.get("dateEncaissement"))) : LocalDate.now();
        jdbc.update("INSERT INTO encaissements_client(facture_client_id,montant,date_encaissement,mode_paiement,reference,created_at) VALUES (?,?,?,?,?,NOW())",
                factureId, montant, d, body.getOrDefault("modePaiement","ESPECES"), body.getOrDefault("reference",""));
        BigDecimal nouveau = deja.add(montant);
        jdbc.update("UPDATE factures_client SET statut=? WHERE id=?", nouveau.compareTo((BigDecimal)f.get("montant_total"))>=0 ? "PAYEE" : "PAYEE_PARTIEL", factureId);
        audit.log(actor.getId(),"ENCAISSEMENT","FACTURE_CLIENT",factureId,"Encaissement "+montant);
        return Map.of("ok", true, "reste", ((BigDecimal)f.get("montant_total")).subtract(nouveau));
    }
}
