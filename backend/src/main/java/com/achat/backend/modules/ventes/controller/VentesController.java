package com.achat.backend.modules.ventes.controller;
import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import com.achat.backend.modules.ventes.service.VentesService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController
@RequestMapping("/api/ventes")
public class VentesController {
    private final VentesService service;
    public VentesController(VentesService service){ this.service = service; }

    @GetMapping("/references")
    public Map<String,Object> references() {
        return Map.of("clients", service.clients(), "articles", service.articlesDisponibles());
    }

    @GetMapping
    public Map<String,Object> overview() {
        return Map.of("devis", service.devis(), "commandes", service.commandes(), "lignesCommandes", service.lignesCommandes(), "factures", service.factures());
    }

    @GetMapping("/clients") public List<Map<String,Object>> clients(){ return service.clients(); }
    @PostMapping("/clients") public Map<String,Object> creerClient(@AuthenticationPrincipal AuthUserPrincipal p, @RequestBody Map<String,Object> b){ return service.creerClient(p,b); }

    @GetMapping("/devis") public List<Map<String,Object>> devis(){ return service.devis(); }
    @GetMapping("/devis/{id}/lignes") public List<Map<String,Object>> lignesDevis(@PathVariable Integer id){ return service.lignesDevis(id); }
    @PostMapping("/devis") public Map<String,Object> creerDevis(@AuthenticationPrincipal AuthUserPrincipal p, @RequestBody Map<String,Object> b){ return service.creerDevis(p,b); }
    @PostMapping("/devis/{id}/statut") public Map<String,Object> statutDevis(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id, @RequestBody Map<String,Object> b){ return service.statutDevis(p,id,String.valueOf(b.get("statut"))); }

    @PostMapping("/devis/{id}/accepter")
    public Map<String,Object> accepter(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id){
        service.statutDevis(p,id,"ACCEPTE");
        Map<String,Object> cmd = service.creerCommandeDepuisDevis(p,id);
        Integer commandeId = ((Number)cmd.get("id")).intValue();
        service.reserver(p, commandeId);
        return Map.of("ok", true, "commandeId", commandeId);
    }

    @GetMapping("/commandes") public List<Map<String,Object>> commandes(){ return service.commandes(); }
    @PostMapping("/devis/{id}/commande") public Map<String,Object> creerCommande(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id){ return service.creerCommandeDepuisDevis(p,id); }
    @PostMapping("/commandes/{id}/reserver") public Map<String,Object> reserver(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id){ return service.reserver(p,id); }
    @PostMapping("/commandes/{id}/livrer") public Map<String,Object> livrer(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id, @RequestBody Map<String,Object> b){
        @SuppressWarnings("unchecked") List<Map<String,Object>> lignes = (List<Map<String,Object>>) b.getOrDefault("lignes", List.of());
        return service.livrer(p,id,lignes);
    }
    @PostMapping("/commandes/{id}/livraisons") public Map<String,Object> livrerAlias(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id, @RequestBody Map<String,Object> b){ return livrer(p,id,b); }

    @GetMapping("/factures") public List<Map<String,Object>> factures(){ return service.factures(); }
    @PostMapping("/commandes/{id}/facturer") public Map<String,Object> facturer(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id){ return service.facturer(p,id); }
    @PostMapping("/commandes/{id}/factures") public Map<String,Object> facturerAlias(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id){ return service.facturer(p,id); }
    @PostMapping("/factures/{id}/encaisser") public Map<String,Object> encaisser(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id, @RequestBody Map<String,Object> b){ return service.encaisser(p,id,b); }
    @PostMapping("/factures/{id}/encaissements") public Map<String,Object> encaisserAlias(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id, @RequestBody Map<String,Object> b){ return service.encaisser(p,id,b); }
}
