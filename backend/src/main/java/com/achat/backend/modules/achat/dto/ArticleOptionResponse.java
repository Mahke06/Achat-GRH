package com.achat.backend.modules.achat.dto;
import java.math.BigDecimal;
public record ArticleOptionResponse(Integer id, String sku, String libelle, String unite,
        boolean matierePremiere, boolean surplusReceptionAutorise,
        BigDecimal stockDisponible, BigDecimal stockQuarantaine) { }
