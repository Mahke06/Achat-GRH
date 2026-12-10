package com.achat.backend.modules.vente.service;

import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class VenteService {
    private final JdbcTemplate jdbc;
    public VenteService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Map<String, Object> references() {
        return Map.of("clients", jdbc.queryForList("SELECT id,code,nom,email FROM clients WHERE actif=TRUE ORDER BY nom"),
                "articles", jdbc.queryForList("SELECT id,sku,libelle,unite,stock_disponible FROM articles WHERE actif=TRUE ORDER BY libelle"));
    }
    public Map<String, Object> documents() {
        return Map.of("devis", jdbc.queryForList("SELECT d.*,c.nom AS client_nom FROM devis_clients d JOIN clients c ON c.id=d.client_id ORDER BY d.id DESC"),
                "commandes", jdbc.queryForList("SELECT c.*,cl.nom AS client_nom FROM commandes_client c JOIN clients cl ON cl.id=c.client_id ORDER BY c.id DESC"),
                "lignesCommandes", jdbc.queryForList("SELECT l.*,a.libelle AS article_libelle,a.unite FROM lignes_commande_client l JOIN articles a ON a.id=l.article_id ORDER BY l.id"),
                "factures", jdbc.queryForList("SELECT f.*,c.numero AS commande_numero FROM factures_client f JOIN commandes_client c ON c.id=f.commande_client_id ORDER BY f.id DESC"));
    }

    @Transactional
    public Map<String, Object> creerDevis(AuthUserPrincipal actor, Integer clientId, List<Map<String,Object>> lines) {
        requireRole(actor, "VENDEUR", "ADMIN");
        if (clientId == null || lines == null || lines.isEmpty()) throw bad("Client et lignes du devis requis.");
        BigDecimal total = BigDecimal.ZERO;
        for (var line : lines) {
            BigDecimal q = decimal(line.get("quantite")), p = decimal(line.get("prixUnitaire"));
            if (q.signum() <= 0 || p.signum() < 0) throw bad("Quantité ou prix invalide.");
            total = total.add(q.multiply(p));
        }
        String number = nextNumber("DEV", "devis_clients");
        Integer id = jdbc.queryForObject("INSERT INTO devis_clients(numero,client_id,statut,montant_total) VALUES (?,?,'BROUILLON',?) RETURNING id", Integer.class, number, clientId, total);
        for (var line : lines) jdbc.update("INSERT INTO lignes_devis_client(devis_id,article_id,quantite,prix_unitaire) VALUES (?,?,?,?)", id, integer(line.get("articleId")), decimal(line.get("quantite")), decimal(line.get("prixUnitaire")));
        audit(actor,"DEVIS_CREE","DEVIS_CLIENT",id,number);
        return Map.of("id",id,"numero",number,"statut","BROUILLON","montantTotal",total);
    }

    @Transactional
    public Map<String,Object> accepterDevis(Integer devisId, AuthUserPrincipal actor) {
        requireRole(actor,"VENDEUR","ADMIN");
        List<Map<String,Object>> docs=jdbc.queryForList("SELECT * FROM devis_clients WHERE id=? FOR UPDATE",devisId);
        if(docs.isEmpty()) throw notFound("Devis introuvable.");
        var devis=docs.getFirst(); if(!List.of("BROUILLON","ENVOYE").contains(devis.get("statut"))) throw conflict("Le devis n’est pas acceptables.");
        List<Map<String,Object>> lines=jdbc.queryForList("SELECT * FROM lignes_devis_client WHERE devis_id=?",devisId);
        if(lines.isEmpty()) throw conflict("Le devis ne contient aucune ligne.");
        String number=nextNumber("CC","commandes_client");
        Integer order=jdbc.queryForObject("INSERT INTO commandes_client(numero,client_id,devis_id,statut,montant_total) VALUES (?,?,?,'RESERVEE',?) RETURNING id",Integer.class,number,devis.get("client_id"),devisId,devis.get("montant_total"));
        for(var line:lines){
            Integer articleId=((Number)line.get("article_id")).intValue(); BigDecimal qty=(BigDecimal)line.get("quantite");
            Map<String,Object> article=lockArticle(articleId); BigDecimal available=(BigDecimal)article.get("stock_disponible");
            BigDecimal reserved=jdbc.queryForObject("SELECT COALESCE(SUM(quantite_reservee-quantite_livree),0) FROM lignes_commande_client WHERE article_id=?",BigDecimal.class,articleId);
            if(available.subtract(reserved==null?BigDecimal.ZERO:reserved).compareTo(qty)<0) throw conflict("Stock disponible insuffisant pour l’article #"+articleId);
            jdbc.update("INSERT INTO lignes_commande_client(commande_client_id,article_id,quantite,quantite_reservee,prix_unitaire) VALUES (?,?,?, ?,?)",order,articleId,qty,qty,line.get("prix_unitaire"));
        }
        jdbc.update("UPDATE devis_clients SET statut='ACCEPTE' WHERE id=?",devisId); audit(actor,"COMMANDE_CLIENT_CREEE","COMMANDE_CLIENT",order,"Réservation depuis "+devis.get("numero"));
        return Map.of("id",order,"numero",number,"statut","RESERVEE");
    }

    @Transactional
    public Map<String,Object> livrer(Integer orderId, AuthUserPrincipal actor, List<Map<String,Object>> lines) {
        requireRole(actor,"VENDEUR","MAGASINIER","ADMIN");
        List<Map<String,Object>> orders=jdbc.queryForList("SELECT * FROM commandes_client WHERE id=? FOR UPDATE",orderId);
        if(orders.isEmpty()) throw notFound("Commande client introuvable.");
        if(lines==null||lines.isEmpty()) throw bad("Ajoutez les quantités à livrer.");
        String number=nextNumber("LIV","livraisons_client");
        Integer delivery=jdbc.queryForObject("INSERT INTO livraisons_client(numero,commande_client_id,statut) VALUES (?,?,'LIVREE') RETURNING id",Integer.class,number,orderId);
        for(var line:lines){
            Integer lineId=integer(line.get("ligneCommandeClientId")); BigDecimal qty=decimal(line.get("quantite"));
            if(qty.signum()<=0) throw bad("La quantité livrée doit être positive.");
            List<Map<String,Object>> orderLines=jdbc.queryForList("SELECT * FROM lignes_commande_client WHERE id=? AND commande_client_id=? FOR UPDATE",lineId,orderId);
            if(orderLines.isEmpty()) throw bad("Ligne de commande incorrecte.");
            var orderLine=orderLines.getFirst(); BigDecimal remaining=((BigDecimal)orderLine.get("quantite_reservee")).subtract((BigDecimal)orderLine.get("quantite_livree"));
            if(qty.compareTo(remaining)>0) throw conflict("La livraison dépasse la quantité réservée.");
            Integer articleId=((Number)orderLine.get("article_id")).intValue(); Map<String,Object> article=lockArticle(articleId); BigDecimal stock=(BigDecimal)article.get("stock_disponible");
            if(qty.compareTo(stock)>0) throw conflict("Stock physique insuffisant.");
            jdbc.update("INSERT INTO lignes_livraison_client(livraison_id,ligne_commande_client_id,article_id,quantite_livree) VALUES (?,?,?,?)",delivery,lineId,articleId,qty);
            jdbc.update("UPDATE lignes_commande_client SET quantite_livree=quantite_livree+? WHERE id=?",qty,lineId);
            jdbc.update("UPDATE articles SET stock_disponible=stock_disponible-? WHERE id=?",qty,articleId);
            jdbc.update("INSERT INTO mouvements_stock(article_id,type_mouvement,quantite,sens,emplacement_source_id,document_type,document_id,motif,created_by) VALUES (?,'SORTIE',?,'OUT',(SELECT id FROM emplacements_stock WHERE code='DISPO'),'LIVRAISON',?,'Livraison client',?)",articleId,qty,delivery,actor.getId());
        }
        jdbc.update("UPDATE commandes_client SET statut=CASE WHEN NOT EXISTS (SELECT 1 FROM lignes_commande_client WHERE commande_client_id=? AND quantite_livree<quantite) THEN 'LIVREE' ELSE 'RESERVEE' END WHERE id=?",orderId,orderId);
        audit(actor,"LIVRAISON_CLIENT_CREEE","LIVRAISON_CLIENT",delivery,number); return Map.of("id",delivery,"numero",number);
    }

    @Transactional
    public Map<String,Object> facturer(Integer orderId, AuthUserPrincipal actor) {
        requireRole(actor,"FINANCE","ADMIN");
        List<Map<String,Object>> orders=jdbc.queryForList("SELECT * FROM commandes_client WHERE id=? FOR UPDATE",orderId);
        if(orders.isEmpty()) throw notFound("Commande client introuvable.");
        BigDecimal amount=jdbc.queryForObject("SELECT COALESCE(SUM(quantite_livree*prix_unitaire),0) FROM lignes_commande_client WHERE commande_client_id=?",BigDecimal.class,orderId);
        if(amount.signum()<=0) throw conflict("Aucune quantité livrée à facturer.");
        String number=nextNumber("FC","factures_client");
        Integer id=jdbc.queryForObject("INSERT INTO factures_client(numero_facture,commande_client_id,montant_total) VALUES (?,?,?) RETURNING id",Integer.class,number,orderId,amount);
        jdbc.update("UPDATE commandes_client SET statut='FACTUREE' WHERE id=?",orderId); audit(actor,"FACTURE_CLIENT_EMISE","FACTURE_CLIENT",id,number);
        return Map.of("id",id,"numeroFacture",number,"montantTotal",amount,"statut","EMISE");
    }

    @Transactional
    public Map<String,Object> encaisser(Integer invoiceId, AuthUserPrincipal actor, BigDecimal amount, LocalDate date, String mode, String reference) {
        requireRole(actor,"FINANCE","ADMIN");
        if(amount==null||amount.signum()<=0) throw bad("Le montant encaissé doit être positif.");
        List<Map<String,Object>> invoices=jdbc.queryForList("SELECT * FROM factures_client WHERE id=? FOR UPDATE",invoiceId);
        if(invoices.isEmpty()) throw notFound("Facture client introuvable.");
        var invoice=invoices.getFirst(); BigDecimal paid=jdbc.queryForObject("SELECT COALESCE(SUM(montant),0) FROM encaissements_client WHERE facture_client_id=?",BigDecimal.class,invoiceId);
        if(paid.add(amount).compareTo((BigDecimal)invoice.get("montant_total"))>0) throw conflict("L’encaissement dépasse le solde de la facture.");
        jdbc.update("INSERT INTO encaissements_client(facture_client_id,montant,date_encaissement,mode_paiement,reference) VALUES (?,?,?,?,?)",invoiceId,amount,date==null?LocalDate.now():date,mode,reference);
        BigDecimal now=paid.add(amount); String status=now.compareTo((BigDecimal)invoice.get("montant_total"))==0?"PAYEE":"PAYEE_PARTIEL";
        jdbc.update("UPDATE factures_client SET statut=? WHERE id=?",status,invoiceId); audit(actor,"ENCAISSEMENT_CLIENT","FACTURE_CLIENT",invoiceId,amount.toString());
        return Map.of("factureId",invoiceId,"statut",status,"dejaEncaisse",now);
    }

    private Map<String,Object> lockArticle(Integer id){List<Map<String,Object>> a=jdbc.queryForList("SELECT id,stock_disponible FROM articles WHERE id=? AND actif=TRUE FOR UPDATE",id);if(a.isEmpty())throw bad("Article inactif ou introuvable.");return a.getFirst();}
    private String nextNumber(String prefix,String table){Integer n=jdbc.queryForObject("SELECT COALESCE(MAX(id),0)+1 FROM "+table,Integer.class);return prefix+"-"+LocalDate.now().getYear()+"-"+String.format("%05d",n);}
    private void audit(AuthUserPrincipal actor,String action,String type,Integer id,String detail){jdbc.update("INSERT INTO audit_logs(user_id,action,document_type,document_id,details) VALUES (?,?,?,?,?)",actor.getId(),action,type,id,detail);}
    private static BigDecimal decimal(Object value){try{return new BigDecimal(String.valueOf(value));}catch(RuntimeException e){throw bad("Valeur numérique invalide.");}}
    private static Integer integer(Object value){try{return Integer.valueOf(String.valueOf(value));}catch(RuntimeException e){throw bad("Identifiant invalide.");}}
    private static void requireRole(AuthUserPrincipal actor,String...roles){if(actor==null||actor.getRoles().stream().noneMatch(r->List.of(roles).stream().anyMatch(r::equalsIgnoreCase)))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Rôle non autorisé.");}
    private static ResponseStatusException bad(String m){return new ResponseStatusException(HttpStatus.BAD_REQUEST,m);} private static ResponseStatusException conflict(String m){return new ResponseStatusException(HttpStatus.CONFLICT,m);} private static ResponseStatusException notFound(String m){return new ResponseStatusException(HttpStatus.NOT_FOUND,m);}
}
