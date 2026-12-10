package com.achat.backend.modules.achat.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record DemandeAchatSummaryResponse(
    Integer id,
    String numero,
    LocalDate dateSouhaitee,
    String priorite,
    String typeBesoin,
    String statut,
    String statutLibelle,
    BigDecimal montantEstime,
    OffsetDateTime createdAt
) { }
