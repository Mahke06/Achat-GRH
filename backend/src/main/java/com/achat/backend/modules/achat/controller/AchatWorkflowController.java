package com.achat.backend.modules.achat.controller;

import com.achat.backend.modules.achat.service.AchatWorkflowService;
import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/achats")
public class AchatWorkflowController {
    private final AchatWorkflowService workflow;
    public AchatWorkflowController(AchatWorkflowService workflow) { this.workflow = workflow; }

    @GetMapping("/fournisseurs")
    public List<Map<String, Object>> fournisseurs() { return workflow.fournisseursActifs(); }

    @GetMapping("/demandes/{id}/proformas")
    public List<Map<String, Object>> proformas(@PathVariable Integer id) { return workflow.proformasDeDemande(id); }

    @GetMapping("/demandes/{id}/choix")
    public List<Map<String, Object>> choix(@PathVariable Integer id) { return workflow.choixDeDemande(id); }

    @PostMapping("/demandes/{id}/proformas")
    public Map<String, Object> creerProforma(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked") List<Map<String,Object>> lignes = (List<Map<String,Object>>) body.getOrDefault("lignes", List.of());
        return workflow.creerProforma(id, principal, toInt(body.get("fournisseurId")), (String) body.get("referenceProforma"),
                toInt(body.get("delaiLivraisonJours")), toInt(body.get("delaiPaiementJours")),
                (String) body.get("conditions"), (String) body.get("qualiteNote"), lignes);
    }

    @PostMapping("/demandes/{id}/budget-confirmation")
    public Map<String, Object> confirmerBudget(@AuthenticationPrincipal AuthUserPrincipal principal,
            @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        return workflow.confirmerBudget(id, principal, (String) body.get("commentaire"));
    }

    @PostMapping("/demandes/{id}/choix")
    public Map<String, Object> enregistrerChoix(@AuthenticationPrincipal AuthUserPrincipal principal,
            @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        return workflow.enregistrerChoix(id, toInt(body.get("proformaId")), (String) body.get("acteurRole"),
            (String) body.get("decision"), (String) body.get("prioriteAppliquee"), (String) body.get("commentaire"), principal);
    }

    @PostMapping("/proformas/{id}/generer-bc")
    public Map<String, Object> genererBc(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id) {
        return workflow.genererBcDepuisProforma(id, principal);
    }

    @GetMapping("/bons-commande")
    public List<Map<String, Object>> bcs() { return workflow.listeBonsCommande(); }

    @GetMapping("/bons-commande/{id}")
    public Map<String, Object> bc(@PathVariable Integer id) { return workflow.detailBc(id); }

    @PostMapping("/bons-commande/{id}/approbation")
    public Map<String, Object> approuverBc(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id) {
        return workflow.approuverBonCommande(id, principal);
    }

    @GetMapping("/bons-commande/{id}/receptions")
    public List<Map<String, Object>> receptions(@PathVariable Integer id) { return workflow.receptionsDeBc(id); }

    @PostMapping("/bons-commande/{id}/receptions")
    public Map<String, Object> creerReception(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked") List<Map<String,Object>> lignes = (List<Map<String,Object>>) body.getOrDefault("lignes", List.of());
        return workflow.creerReception(principal, id, (String) body.get("numeroBlFournisseur"), (String) body.get("commentaire"), lignes);
    }

    @PostMapping("/receptions/{id}/valider")
    public Map<String, Object> validerReception(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id) {
        return workflow.validerReception(id, principal);
    }

    @GetMapping("/bons-commande/{id}/factures")
    public List<Map<String, Object>> factures(@PathVariable Integer id) { return workflow.facturesDeBc(id); }

    @PostMapping("/bons-commande/{id}/factures")
    public Map<String, Object> creerFacture(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked") List<Map<String,Object>> lignes = (List<Map<String,Object>>) body.getOrDefault("lignes", List.of());
        LocalDate date = body.get("dateFacture") == null ? LocalDate.now() : LocalDate.parse(String.valueOf(body.get("dateFacture")));
        return workflow.creerFacture(id, principal, String.valueOf(body.get("numeroFacture")), date, lignes);
    }

    @PostMapping("/factures/{id}/exception-finance")
    public Map<String, Object> resoudreLitige(@AuthenticationPrincipal AuthUserPrincipal principal,
            @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        return workflow.resoudreLitige(id, principal, (String) body.get("commentaire"));
    }

    @PostMapping("/factures/{id}/paiements")
    public Map<String, Object> enregistrerPaiement(@AuthenticationPrincipal AuthUserPrincipal principal,
            @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        LocalDate date = body.get("datePaiement") == null ? LocalDate.now() : LocalDate.parse(String.valueOf(body.get("datePaiement")));
        java.math.BigDecimal amount = body.get("montant") == null ? null : new java.math.BigDecimal(String.valueOf(body.get("montant")));
        boolean surplus = Boolean.parseBoolean(String.valueOf(body.getOrDefault("estPaiementSurplus", false)));
        return workflow.enregistrerPaiement(id, principal, amount, date, (String) body.get("modePaiement"),
            (String) body.get("referencePaiement"), surplus);
    }

    @PostMapping("/bons-commande/{id}/avenant")
    public Map<String, Object> avenant(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        java.math.BigDecimal montant = body.get("nouveauMontant") == null || String.valueOf(body.get("nouveauMontant")).isBlank() ? null : new java.math.BigDecimal(String.valueOf(body.get("nouveauMontant")));
        LocalDate date = body.get("nouvelleDateLivraison") == null || String.valueOf(body.get("nouvelleDateLivraison")).isBlank() ? null : LocalDate.parse(String.valueOf(body.get("nouvelleDateLivraison")));
        return workflow.creerAvenant(id, principal, (String) body.get("motif"), montant, date);
    }

    @PostMapping("/receptions/{id}/bon-retour")
    public Map<String, Object> bonRetour(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        return workflow.creerBonRetour(id, principal, (String) body.getOrDefault("motif", "Retour fournisseur"));
    }

    @PostMapping("/receptions/{id}/reclamation")
    public Map<String, Object> reclamation(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        return workflow.creerReclamation(id, toInt(body.get("ligneBonCommandeId")), principal,
                String.valueOf(body.getOrDefault("type", "")), String.valueOf(body.getOrDefault("commentaire", "")));
    }

    private Integer toInt(Object o) { return o == null ? null : Integer.valueOf(String.valueOf(o)); }
}
