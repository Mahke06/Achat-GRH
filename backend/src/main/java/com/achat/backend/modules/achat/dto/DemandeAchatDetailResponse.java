package com.achat.backend.modules.achat.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record DemandeAchatDetailResponse(
    Integer id,
    String numero,
    Integer demandeurId,
    LocalDate dateSouhaitee,
    String centreCout,
    String justification,
    String priorite,
    String typeBesoin,
    String statut,
    String statutLibelle,
    BigDecimal montantEstime,
    boolean budgetConfirme,
    OffsetDateTime createdAt,
    OffsetDateTime submittedAt,
    List<LigneResponse> lignes
) {
    public record LigneResponse(Integer id, Integer articleId, String articleLibelle, String unite,
            BigDecimal quantite, BigDecimal prixEstime, String motif) { }
}
