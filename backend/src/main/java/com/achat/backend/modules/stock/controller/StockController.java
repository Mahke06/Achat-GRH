package com.achat.backend.modules.stock.controller;

import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import com.achat.backend.modules.stock.service.StockService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@RestController
@RequestMapping("/api/stock")
public class StockController {
    private final StockService stock;
    public StockController(StockService stock) { this.stock = stock; }

    @GetMapping("/articles")
    public List<Map<String, Object>> articles() { return stock.articles(); }

    @GetMapping("/mouvements")
    public List<Map<String, Object>> mouvements(@RequestParam(required = false) Integer articleId) { return stock.mouvements(articleId); }

    @PostMapping("/mouvements")
    public Map<String, Object> mouvement(@AuthenticationPrincipal AuthUserPrincipal principal, @RequestBody Map<String, Object> body) {
        return stock.creerMouvement(principal, body);
    }

    @PostMapping("/articles/{id}/quarantaine")
    public Map<String, Object> quarantaine(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        BigDecimal qte = body.get("quantite") == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(body.get("quantite")));
        String sens = String.valueOf(body.getOrDefault("sens", "VERS_QUARANTAINE"));
        return stock.transfererQuarantaine(principal, id, qte, sens);
    }

    @PostMapping("/articles/{id}/liberer-quarantaine")
    public Map<String, Object> liberer(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        BigDecimal qte = body.get("quantite") == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(body.get("quantite")));
        return stock.transfererQuarantaine(principal, id, qte, "VERS_DISPO");
    }

    @GetMapping("/inventaires")
    public List<Map<String, Object>> inventaires() { return stock.inventaires(); }

    @GetMapping("/inventaires/{id}/lignes")
    public List<Map<String, Object>> lignes(@PathVariable Integer id) { return stock.lignesInventaire(id); }

    @PostMapping("/inventaires")
    public Map<String, Object> creer(@AuthenticationPrincipal AuthUserPrincipal principal, @RequestBody(required = false) Map<String, Object> body) {
        Map<String,Object> created = stock.creerInventaire(principal);
        if (body != null && body.get("lignes") instanceof List<?> lignesRaw) {
            @SuppressWarnings("unchecked") List<Map<String,Object>> lignes = (List<Map<String,Object>>) lignesRaw;
            // map articleId->ligne id
            Integer invId = (Integer) created.get("id");
            var existing = stock.lignesInventaire(invId);
            for (var in : lignes) {
                Object artId = in.get("articleId");
                for (var ex : existing) {
                    if (Objects.equals(ex.get("articleId"), ((Number)artId).intValue())) {
                        in.put("id", ex.get("id"));
                    }
                }
            }
            stock.enregistrerComptage(principal, (Integer) created.get("id"), lignes);
        }
        return created;
    }

    @PostMapping("/inventaires/{id}/comptage")
    public Map<String, Object> comptage(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked") List<Map<String, Object>> lignes = (List<Map<String, Object>>) body.getOrDefault("lignes", List.of());
        return stock.enregistrerComptage(principal, id, lignes);
    }

    @PostMapping("/inventaires/{id}/valider")
    public Map<String, Object> valider(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id) {
        return stock.soumettreInventaire(principal, id);
    }

    @PostMapping("/inventaires/{id}/approuver")
    public Map<String, Object> approuver(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id) {
        return stock.validerInventaire(principal, id);
    }
}
