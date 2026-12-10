package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "lignes_proforma")
public class LigneProformaEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "proforma_id", nullable = false)
    private Integer proformaId;
    @Column(name = "ligne_demande_achat_id")
    private Integer ligneDemandeAchatId;
    @Column(name = "article_id", nullable = false)
    private Integer articleId;
    @Column(nullable = false, precision = 18, scale = 3)
    private BigDecimal quantite;
    @Column(name = "prix_unitaire", nullable = false, precision = 18, scale = 2)
    private BigDecimal prixUnitaire;
    protected LigneProformaEntity() {}
    public LigneProformaEntity(Integer proformaId, Integer ligneDemandeAchatId, Integer articleId, BigDecimal quantite, BigDecimal prixUnitaire) {
        this.proformaId = proformaId; this.ligneDemandeAchatId = ligneDemandeAchatId; this.articleId = articleId; this.quantite = quantite; this.prixUnitaire = prixUnitaire;
    }
    public Integer getId() { return id; }
    public Integer getProformaId() { return proformaId; }
    public Integer getLigneDemandeAchatId() { return ligneDemandeAchatId; }
    public Integer getArticleId() { return articleId; }
    public BigDecimal getQuantite() { return quantite; }
    public BigDecimal getPrixUnitaire() { return prixUnitaire; }
}
