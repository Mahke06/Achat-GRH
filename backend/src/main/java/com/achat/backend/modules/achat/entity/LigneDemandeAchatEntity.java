package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "lignes_demande_achat")
public class LigneDemandeAchatEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "demande_achat_id", nullable = false)
    private Integer demandeAchatId;
    @Column(name = "article_id", nullable = false)
    private Integer articleId;
    @Column(nullable = false, precision = 18, scale = 3)
    private BigDecimal quantite;
    @Column(name = "prix_estime", nullable = false, precision = 18, scale = 2)
    private BigDecimal prixEstime = BigDecimal.ZERO;
    @Column(columnDefinition = "TEXT")
    private String motif;

    protected LigneDemandeAchatEntity() { }
    public LigneDemandeAchatEntity(Integer demandeAchatId, Integer articleId, BigDecimal quantite, BigDecimal prixEstime, String motif) {
        this.demandeAchatId = demandeAchatId; this.articleId = articleId; this.quantite = quantite; this.prixEstime = prixEstime; this.motif = motif;
    }
    public Integer getId() { return id; }
    public Integer getDemandeAchatId() { return demandeAchatId; }
    public Integer getArticleId() { return articleId; }
    public BigDecimal getQuantite() { return quantite; }
    public BigDecimal getPrixEstime() { return prixEstime; }
    public String getMotif() { return motif; }
}
