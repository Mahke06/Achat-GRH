package com.achat.backend.modules.admin.service;
import com.achat.backend.modules.achat.service.AuditService;
import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
@Service
public class AdminService {
    private final JdbcTemplate jdbc; private final AuditService audit;
    public AdminService(JdbcTemplate jdbc, AuditService audit){ this.jdbc = jdbc; this.audit = audit; }
    private void requireAdmin(AuthUserPrincipal a){ if (a.getRoles().stream().noneMatch(r->r.equalsIgnoreCase("ADMIN"))) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Admin requis"); }

    public List<Map<String,Object>> users(){ return jdbc.queryForList("""
        SELECT u.id,u.username,u.email,NOT u.is_suspended AS actif, COALESCE(string_agg(r.code,',' ORDER BY r.code),'') AS roles
        FROM users u LEFT JOIN user_roles ur ON ur.user_id=u.id LEFT JOIN roles r ON r.id=ur.role_id
        GROUP BY u.id,u.username,u.email,u.is_suspended ORDER BY u.username"""); }
    public List<Map<String,Object>> roles(){ return jdbc.queryForList("SELECT id,code,libelle FROM roles ORDER BY code"); }
    @Transactional
    public Map<String,Object> setUserRoles(AuthUserPrincipal actor, Integer userId, List<String> roleCodes){
        requireAdmin(actor);
        jdbc.update("DELETE FROM user_roles WHERE user_id=?", userId);
        for (String code: roleCodes){
            Integer roleId = jdbc.queryForObject("SELECT id FROM roles WHERE code=?", Integer.class, code);
            if (roleId!=null) jdbc.update("INSERT INTO user_roles(user_id,role_id) VALUES (?,?) ON CONFLICT DO NOTHING", userId, roleId);
        }
        audit.log(actor.getId(),"USER_ROLES","USER",userId,String.join(",",roleCodes));
        return Map.of("ok", true);
    }

    public List<Map<String,Object>> parametres(){ return jdbc.queryForList("SELECT cle, valeur, description FROM parametres_systeme ORDER BY cle"); }
    @Transactional
    public Map<String,Object> upsertParam(AuthUserPrincipal actor, String cle, String valeur){
        requireAdmin(actor);
        Set<String> numericParams = Set.of("MIN_PROFORMAS", "TOLERANCE_PRIX_PCT", "TOLERANCE_QTE_PCT",
                "SEUIL_COMPARAISON_PRIX_PCT", "SEUIL_COMPARAISON_LIVRAISON_JOURS", "SEUIL_COMPARAISON_PAIEMENT_JOURS");
        Set<String> allowed = new HashSet<>(numericParams);
        allowed.add("VALIDATION_DA_CUMULATIVE");
        allowed.add("CHOIX_FOURNISSEUR_FINAL_ROLE");
        if (!allowed.contains(cle)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paramètre métier inconnu.");
        if (valeur == null || valeur.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Valeur obligatoire.");
        if (numericParams.contains(cle)) {
            try {
                java.math.BigDecimal value = new java.math.BigDecimal(valeur);
                if (value.compareTo(java.math.BigDecimal.ZERO) < 0 || ("MIN_PROFORMAS".equals(cle) && value.intValueExact() < 3))
                    throw new NumberFormatException();
            } catch (NumberFormatException | ArithmeticException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Valeur numérique invalide pour " + cle + ".");
            }
        } else if ("VALIDATION_DA_CUMULATIVE".equals(cle) && !List.of("true", "false").contains(valeur.toLowerCase())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Utilisez true ou false.");
        } else if ("CHOIX_FOURNISSEUR_FINAL_ROLE".equals(cle) && !"DIRECTION".equalsIgnoreCase(valeur)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le rôle final du circuit doit rester DIRECTION.");
        }
        jdbc.update("""
            INSERT INTO parametres_systeme(cle,valeur,description) VALUES (?,?,COALESCE((SELECT description FROM parametres_systeme WHERE cle=?),''))
            ON CONFLICT (cle) DO UPDATE SET valeur=EXCLUDED.valeur, updated_at=NOW()""", cle, valeur, cle);
        audit.log(actor.getId(),"PARAM_UPDATE","PARAMETRE",null,cle+"="+valeur);
        return Map.of("ok", true);
    }

    public List<Map<String,Object>> auditLogs(){ return jdbc.queryForList("""
        SELECT a.id, a.action, a.document_type AS "documentType", a.document_id AS "documentId", a.details, a.created_at AS "createdAt",
               u.username AS "username"
        FROM audit_logs a LEFT JOIN users u ON u.id=a.user_id ORDER BY a.created_at DESC LIMIT 200"""); }
}
