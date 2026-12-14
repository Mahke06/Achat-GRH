package com.achat.backend.modules.vente.controller;

import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import com.achat.backend.modules.vente.service.VenteService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/vente-legacy")
public class VenteController {
    private final VenteService service;
    public VenteController(VenteService service) { this.service = service; }

    @GetMapping("/references") public Map<String,Object> references() { return service.references(); }
    @GetMapping public Map<String,Object> documents() { return service.documents(); }
    @PostMapping("/devis") public Map<String,Object> creerDevis(@AuthenticationPrincipal AuthUserPrincipal actor,@RequestBody Map<String,Object> body) {
        @SuppressWarnings("unchecked") List<Map<String,Object>> lines=(List<Map<String,Object>>)body.get("lignes");
        return service.creerDevis(actor,integer(body.get("clientId")),lines);
    }
    @PostMapping("/devis/{id}/accepter") public Map<String,Object> accepter(@PathVariable Integer id,@AuthenticationPrincipal AuthUserPrincipal actor){return service.accepterDevis(id,actor);}
    @PostMapping("/commandes/{id}/livraisons") public Map<String,Object> livrer(@PathVariable Integer id,@AuthenticationPrincipal AuthUserPrincipal actor,@RequestBody Map<String,Object> body){
        @SuppressWarnings("unchecked") List<Map<String,Object>> lines=(List<Map<String,Object>>)body.get("lignes");return service.livrer(id,actor,lines);
    }
    @PostMapping("/commandes/{id}/factures") public Map<String,Object> facturer(@PathVariable Integer id,@AuthenticationPrincipal AuthUserPrincipal actor){return service.facturer(id,actor);}
    @PostMapping("/factures/{id}/encaissements") public Map<String,Object> encaisser(@PathVariable Integer id,@AuthenticationPrincipal AuthUserPrincipal actor,@RequestBody Map<String,Object> body){
        BigDecimal amount=body.get("montant")==null?null:new BigDecimal(String.valueOf(body.get("montant")));
        LocalDate date=body.get("dateEncaissement")==null?LocalDate.now():LocalDate.parse(String.valueOf(body.get("dateEncaissement")));
        return service.encaisser(id,actor,amount,date,(String)body.get("modePaiement"),(String)body.get("reference"));
    }
    private Integer integer(Object value){return value==null?null:Integer.valueOf(String.valueOf(value));}
}
