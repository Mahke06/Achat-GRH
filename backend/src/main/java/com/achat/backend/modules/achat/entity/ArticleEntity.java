package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "articles")
public class ArticleEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(nullable = false, unique = true, length = 60)
    private String sku;
    @Column(nullable = false, length = 200)
    private String libelle;
    @Column(nullable = false, length = 30)
    private String unite = "UNITE";
    @Column(name = "est_matiere_premiere", nullable = false)
    private boolean matierePremiere;
    @Column(name = "surplus_reception_autorise", nullable = false)
    private boolean surplusReceptionAutorise;
    @Column(name = "stock_disponible", nullable = false, precision = 18, scale = 3)
    private BigDecimal stockDisponible = BigDecimal.ZERO;
    @Column(name = "stock_quarantaine", nullable = false, precision = 18, scale = 3)
    private BigDecimal stockQuarantaine = BigDecimal.ZERO;
    @Column(nullable = false)
    private boolean actif = true;

    protected ArticleEntity() { }
    public ArticleEntity(String sku, String libelle, String unite, boolean matierePremiere, boolean surplusReceptionAutorise) {
        this.sku = sku; this.libelle = libelle; this.unite = unite; this.matierePremiere = matierePremiere; this.surplusReceptionAutorise = surplusReceptionAutorise;
    }
    public Integer getId() { return id; }
    public String getSku() { return sku; }
    public String getLibelle() { return libelle; }
    public String getUnite() { return unite; }
    public boolean isMatierePremiere() { return matierePremiere; }
    public boolean isSurplusReceptionAutorise() { return surplusReceptionAutorise; }
    public BigDecimal getStockDisponible() { return stockDisponible; }
    public BigDecimal getStockQuarantaine() { return stockQuarantaine; }
    public boolean isActif() { return actif; }
}
