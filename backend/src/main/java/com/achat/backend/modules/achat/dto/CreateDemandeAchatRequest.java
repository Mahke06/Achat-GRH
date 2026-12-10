package com.achat.backend.modules.achat.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record CreateDemandeAchatRequest(
    Integer departementId,
    LocalDate dateSouhaitee,
    @Size(max = 100) String centreCout,
    @NotBlank @Size(max = 5000) String justification,
    @NotBlank @Size(max = 30) String priorite,
    @NotBlank @Size(max = 30) String typeBesoin,
    @NotEmpty @Valid List<LigneRequest> lignes
) {
    public record LigneRequest(
        @NotNull Integer articleId,
        @NotNull @DecimalMin(value = "0.001") BigDecimal quantite,
        @NotNull @DecimalMin(value = "0.00") BigDecimal prixEstime,
        @Size(max = 2000) String motif
    ) { }
}
