package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "demandes_achat")
public class DemandeAchatEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(nullable = false, unique = true, length = 40)
    private String numero;
    @Column(name = "demandeur_id", nullable = false)
    private Integer demandeurId;
    @Column(name = "departement_id")
    private Integer departementId;
    @Column(name = "date_souhaitee")
    private LocalDate dateSouhaitee;
    @Column(name = "centre_cout", length = 100)
    private String centreCout;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String justification;
    @Column(nullable = false, length = 30)
    private String priorite = "NORMALE";
    @Column(name = "type_besoin", nullable = false, length = 30)
    private String typeBesoin = "HORS_MP";
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "statut_id", nullable = false)
    private StatutDemandeAchatEntity statut;
    @Column(name = "montant_estime", nullable = false, precision = 18, scale = 2)
    private BigDecimal montantEstime = BigDecimal.ZERO;
    @Column(name = "budget_confirme", nullable = false)
    private boolean budgetConfirme = false;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
    @Column(name = "submitted_at")
    private OffsetDateTime submittedAt;

    protected DemandeAchatEntity() { }
    public DemandeAchatEntity(String numero, Integer demandeurId, Integer departementId, LocalDate dateSouhaitee,
            String centreCout, String justification, String priorite, String typeBesoin, StatutDemandeAchatEntity statut,
            BigDecimal montantEstime, OffsetDateTime now) {
        this.numero = numero; this.demandeurId = demandeurId; this.departementId = departementId; this.dateSouhaitee = dateSouhaitee;
        this.centreCout = centreCout; this.justification = justification; this.priorite = priorite; this.typeBesoin = typeBesoin;
        this.statut = statut; this.montantEstime = montantEstime; this.createdAt = now; this.updatedAt = now;
    }
    public Integer getId() { return id; }
    public String getNumero() { return numero; }
    public Integer getDemandeurId() { return demandeurId; }
    public Integer getDepartementId() { return departementId; }
    public LocalDate getDateSouhaitee() { return dateSouhaitee; }
    public String getCentreCout() { return centreCout; }
    public String getJustification() { return justification; }
    public String getPriorite() { return priorite; }
    public String getTypeBesoin() { return typeBesoin; }
    public StatutDemandeAchatEntity getStatut() { return statut; }
    public BigDecimal getMontantEstime() { return montantEstime; }
    public boolean isBudgetConfirme() { return budgetConfirme; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getSubmittedAt() { return submittedAt; }
    public void setStatut(StatutDemandeAchatEntity statut) { this.statut = statut; }
    public void setSubmittedAt(OffsetDateTime submittedAt) { this.submittedAt = submittedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
