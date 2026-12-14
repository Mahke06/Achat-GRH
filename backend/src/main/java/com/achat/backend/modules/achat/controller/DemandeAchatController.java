package com.achat.backend.modules.achat.controller;

import java.util.List;

import com.achat.backend.modules.achat.dto.*;
import com.achat.backend.modules.achat.service.AchatService;
import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/achats")
public class DemandeAchatController {
    private final AchatService achatService;

    public DemandeAchatController(AchatService achatService) { this.achatService = achatService; }

    @GetMapping("/articles")
    public List<ArticleOptionResponse> articles() { return achatService.articlesActifs(); }

    @GetMapping("/departements")
    public List<java.util.Map<String, Object>> departements() { return achatService.departementsActifs(); }

    @GetMapping("/demandes")
    public List<DemandeAchatSummaryResponse> mesDemandes(@AuthenticationPrincipal AuthUserPrincipal principal) {
        return achatService.mesDemandes(principal.getId());
    }

    @GetMapping("/demandes/validation")
    public List<DemandeAchatDetailResponse> demandesAValider(@AuthenticationPrincipal AuthUserPrincipal principal) {
        return achatService.demandesAValider(principal);
    }

    @GetMapping("/demandes/{id}")
    public DemandeAchatDetailResponse detail(@PathVariable Integer id) { return achatService.detail(id); }

    @PostMapping("/demandes")
    public DemandeAchatDetailResponse creer(@AuthenticationPrincipal AuthUserPrincipal principal,
            @Valid @RequestBody CreateDemandeAchatRequest request) {
        return achatService.creer(principal.getId(), principal, request);
    }

    @PostMapping("/demandes/{id}/soumettre")
    public DemandeAchatDetailResponse soumettre(@AuthenticationPrincipal AuthUserPrincipal principal,
            @PathVariable Integer id) {
        return achatService.soumettre(principal.getId(), id, principal);
    }

    @PostMapping("/demandes/{id}/decision")
    public DemandeAchatDetailResponse decider(@AuthenticationPrincipal AuthUserPrincipal principal,
            @PathVariable Integer id, @Valid @RequestBody DecisionDemandeAchatRequest request) {
        return achatService.decider(id, principal, request);
    }

    @PostMapping("/demandes/{id}/servir-stock")
    public java.util.Map<String, Object> servirDepuisStock(@AuthenticationPrincipal AuthUserPrincipal principal, @PathVariable Integer id) {
        return achatService.servirDepuisStock(id, principal);
    }
}
