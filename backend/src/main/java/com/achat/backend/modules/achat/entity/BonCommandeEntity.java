package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "bons_commande")
public class BonCommandeEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(nullable = false, unique = true, length = 40)
    private String numero;
    @Column(name = "demande_achat_id")
    private Integer demandeAchatId;
    @Column(name = "fournisseur_id", nullable = false)
    private Integer fournisseurId;
    @Column(name = "proforma_id")
    private Integer proformaId;
    @Column(name = "statut_id", nullable = false)
    private Integer statutId;
    @Column(name = "date_commande", nullable = false)
    private LocalDate dateCommande;
    @Column(name = "delai_livraison_jours")
    private Integer delaiLivraisonJours;
    @Column(name = "delai_paiement_jours")
    private Integer delaiPaiementJours;
    @Column(name = "conditions_paiement", columnDefinition = "TEXT")
    private String conditionsPaiement;
    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal taxes = BigDecimal.ZERO;
    @Column(name = "montant_total", nullable = false, precision = 18, scale = 2)
    private BigDecimal montantTotal = BigDecimal.ZERO;
    @Column(name = "version_numero", nullable = false)
    private Integer versionNumero = 1;
    @Column(name = "parent_bon_commande_id")
    private Integer parentBonCommandeId;
    @Column(name = "motif_version", columnDefinition = "TEXT")
    private String motifVersion;
    @Column(name = "created_by")
    private Integer createdBy;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;

    protected BonCommandeEntity() {}
    public BonCommandeEntity(String numero, Integer demandeAchatId, Integer fournisseurId, Integer proformaId, Integer statutId,
            LocalDate dateCommande, Integer delaiLivraisonJours, Integer delaiPaiementJours, String conditionsPaiement,
            BigDecimal montantTotal, Integer createdBy, OffsetDateTime createdAt) {
        this.numero = numero; this.demandeAchatId = demandeAchatId; this.fournisseurId = fournisseurId; this.proformaId = proformaId; this.statutId = statutId;
        this.dateCommande = dateCommande; this.delaiLivraisonJours = delaiLivraisonJours; this.delaiPaiementJours = delaiPaiementJours;
        this.conditionsPaiement = conditionsPaiement; this.montantTotal = montantTotal; this.createdBy = createdBy; this.createdAt = createdAt;
    }
    public Integer getId() { return id; } public String getNumero() { return numero; } public Integer getDemandeAchatId() { return demandeAchatId; }
    public Integer getFournisseurId() { return fournisseurId; } public Integer getProformaId() { return proformaId; }
    public Integer getStatutId() { return statutId; } public void setStatutId(Integer statutId) { this.statutId = statutId; }
    public LocalDate getDateCommande() { return dateCommande; } public BigDecimal getMontantTotal() { return montantTotal; }
    public Integer getVersionNumero() { return versionNumero; } public Integer getParentBonCommandeId() { return parentBonCommandeId; }
    public OffsetDateTime getCreatedAt() { return createdAt; } public OffsetDateTime getApprovedAt() { return approvedAt; }
    public void setApprovedAt(OffsetDateTime approvedAt) { this.approvedAt = approvedAt; }
}
