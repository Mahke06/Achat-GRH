package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "lignes_bon_commande")
public class LigneBonCommandeEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "bon_commande_id", nullable = false)
    private Integer bonCommandeId;
    @Column(name = "ligne_demande_achat_id")
    private Integer ligneDemandeAchatId;
    @Column(name = "article_id", nullable = false)
    private Integer articleId;
    @Column(name = "quantite_commandee", nullable = false, precision = 18, scale = 3)
    private BigDecimal quantiteCommandee;
    @Column(name = "prix_unitaire", nullable = false, precision = 18, scale = 2)
    private BigDecimal prixUnitaire;
    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal taxe = BigDecimal.ZERO;
    protected LigneBonCommandeEntity() {}
    public LigneBonCommandeEntity(Integer bonCommandeId, Integer ligneDemandeAchatId, Integer articleId, BigDecimal quantiteCommandee, BigDecimal prixUnitaire) {
        this.bonCommandeId = bonCommandeId; this.ligneDemandeAchatId = ligneDemandeAchatId; this.articleId = articleId; this.quantiteCommandee = quantiteCommandee; this.prixUnitaire = prixUnitaire;
    }
    public Integer getId() { return id; } public Integer getBonCommandeId() { return bonCommandeId; } public Integer getLigneDemandeAchatId() { return ligneDemandeAchatId; }
    public Integer getArticleId() { return articleId; } public BigDecimal getQuantiteCommandee() { return quantiteCommandee; } public BigDecimal getPrixUnitaire() { return prixUnitaire; }
}
