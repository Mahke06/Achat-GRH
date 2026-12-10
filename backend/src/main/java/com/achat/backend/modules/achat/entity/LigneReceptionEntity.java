package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "lignes_reception")
public class LigneReceptionEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "reception_id", nullable = false)
    private Integer receptionId;
    @Column(name = "ligne_bon_commande_id", nullable = false)
    private Integer ligneBonCommandeId;
    @Column(name = "article_id", nullable = false)
    private Integer articleId;
    @Column(name = "quantite_recue", nullable = false, precision = 18, scale = 3)
    private BigDecimal quantiteRecue = BigDecimal.ZERO;
    @Column(name = "quantite_acceptee", nullable = false, precision = 18, scale = 3)
    private BigDecimal quantiteAcceptee = BigDecimal.ZERO;
    @Column(name = "quantite_refusee", nullable = false, precision = 18, scale = 3)
    private BigDecimal quantiteRefusee = BigDecimal.ZERO;
    @Column(name = "quantite_en_quarantaine", nullable = false, precision = 18, scale = 3)
    private BigDecimal quantiteEnQuarantaine = BigDecimal.ZERO;
    @Column(name = "motif_refus", columnDefinition = "TEXT")
    private String motifRefus;
    protected LigneReceptionEntity() {}
    public LigneReceptionEntity(Integer receptionId, Integer ligneBonCommandeId, Integer articleId, BigDecimal quantiteRecue,
            BigDecimal quantiteAcceptee, BigDecimal quantiteRefusee, BigDecimal quantiteEnQuarantaine, String motifRefus) {
        this.receptionId = receptionId; this.ligneBonCommandeId = ligneBonCommandeId; this.articleId = articleId;
        this.quantiteRecue = quantiteRecue; this.quantiteAcceptee = quantiteAcceptee; this.quantiteRefusee = quantiteRefusee;
        this.quantiteEnQuarantaine = quantiteEnQuarantaine; this.motifRefus = motifRefus;
    }
    public Integer getId() { return id; } public Integer getReceptionId() { return receptionId; } public Integer getLigneBonCommandeId() { return ligneBonCommandeId; }
    public Integer getArticleId() { return articleId; } public BigDecimal getQuantiteRecue() { return quantiteRecue; }
    public BigDecimal getQuantiteAcceptee() { return quantiteAcceptee; } public BigDecimal getQuantiteRefusee() { return quantiteRefusee; }
    public BigDecimal getQuantiteEnQuarantaine() { return quantiteEnQuarantaine; }
}
