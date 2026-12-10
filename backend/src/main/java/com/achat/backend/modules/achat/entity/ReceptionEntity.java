package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "receptions")
public class ReceptionEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(nullable = false, unique = true, length = 40)
    private String numero;
    @Column(name = "bon_commande_id", nullable = false)
    private Integer bonCommandeId;
    @Column(name = "fournisseur_id", nullable = false)
    private Integer fournisseurId;
    @Column(name = "numero_bl_fournisseur", length = 80)
    private String numeroBlFournisseur;
    @Column(name = "date_reception", nullable = false)
    private OffsetDateTime dateReception;
    @Column(name = "receptionneur_id")
    private Integer receptionneurId;
    @Column(nullable = false, length = 20)
    private String statut = "BROUILLON";
    @Column(columnDefinition = "TEXT")
    private String commentaire;
    @Column(name = "stock_applique", nullable = false)
    private boolean stockApplique = false;
    @Column(name = "validated_at")
    private OffsetDateTime validatedAt;

    protected ReceptionEntity() {}
    public ReceptionEntity(String numero, Integer bonCommandeId, Integer fournisseurId, String numeroBlFournisseur,
            OffsetDateTime dateReception, Integer receptionneurId, String commentaire) {
        this.numero = numero; this.bonCommandeId = bonCommandeId; this.fournisseurId = fournisseurId; this.numeroBlFournisseur = numeroBlFournisseur;
        this.dateReception = dateReception; this.receptionneurId = receptionneurId; this.commentaire = commentaire;
    }
    public Integer getId() { return id; } public String getNumero() { return numero; } public Integer getBonCommandeId() { return bonCommandeId; }
    public Integer getFournisseurId() { return fournisseurId; } public String getStatut() { return statut; } public void setStatut(String statut) { this.statut = statut; }
    public boolean isStockApplique() { return stockApplique; } public void setStockApplique(boolean stockApplique) { this.stockApplique = stockApplique; }
    public OffsetDateTime getValidatedAt() { return validatedAt; } public void setValidatedAt(OffsetDateTime validatedAt) { this.validatedAt = validatedAt; }
}
