package com.achat.backend.modules.achat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DecisionDemandeAchatRequest(
        @NotBlank @Pattern(regexp = "APPROUVE|REJETE") String decision,
        @NotBlank @Size(max = 2000) String commentaire) { }
