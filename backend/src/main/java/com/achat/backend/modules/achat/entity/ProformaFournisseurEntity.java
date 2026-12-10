package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "proformas_fournisseur")
public class ProformaFournisseurEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "demande_achat_id", nullable = false)
    private Integer demandeAchatId;
    @Column(name = "fournisseur_id", nullable = false)
    private Integer fournisseurId;
    @Column(name = "reference_proforma", length = 80)
    private String referenceProforma;
    @Column(name = "date_proforma", nullable = false)
    private LocalDate dateProforma;
    @Column(name = "delai_livraison_jours", nullable = false)
    private Integer delaiLivraisonJours;
    @Column(name = "delai_paiement_jours", nullable = false)
    private Integer delaiPaiementJours;
    @Column(columnDefinition = "TEXT")
    private String conditions;
    @Column(name = "qualite_note", length = 120)
    private String qualiteNote;
    @Column(name = "montant_total", nullable = false, precision = 18, scale = 2)
    private BigDecimal montantTotal = BigDecimal.ZERO;
    @Column(nullable = false, length = 10)
    private String devise = "MGA";
    @Column(nullable = false, length = 20)
    private String statut = "RECUE";
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected ProformaFournisseurEntity() {}
    public ProformaFournisseurEntity(Integer demandeAchatId, Integer fournisseurId, String referenceProforma, LocalDate dateProforma,
            Integer delaiLivraisonJours, Integer delaiPaiementJours, String conditions, String qualiteNote, BigDecimal montantTotal, OffsetDateTime createdAt) {
        this.demandeAchatId = demandeAchatId; this.fournisseurId = fournisseurId; this.referenceProforma = referenceProforma; this.dateProforma = dateProforma;
        this.delaiLivraisonJours = delaiLivraisonJours; this.delaiPaiementJours = delaiPaiementJours; this.conditions = conditions; this.qualiteNote = qualiteNote;
        this.montantTotal = montantTotal; this.createdAt = createdAt;
    }
    public Integer getId() { return id; }
    public Integer getDemandeAchatId() { return demandeAchatId; }
    public Integer getFournisseurId() { return fournisseurId; }
    public String getReferenceProforma() { return referenceProforma; }
    public LocalDate getDateProforma() { return dateProforma; }
    public Integer getDelaiLivraisonJours() { return delaiLivraisonJours; }
    public Integer getDelaiPaiementJours() { return delaiPaiementJours; }
    public String getConditions() { return conditions; }
    public String getQualiteNote() { return qualiteNote; }
    public BigDecimal getMontantTotal() { return montantTotal; }
    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; }
}
