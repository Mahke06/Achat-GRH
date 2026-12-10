package com.achat.backend.modules.achat.entity;
import jakarta.persistence.*; import java.math.BigDecimal; import java.time.LocalDate; import java.time.OffsetDateTime;
@Entity @Table(name="paiements_fournisseur")
public class PaiementFournisseurEntity {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Integer id;
  @Column(name="facture_id", nullable=false) private Integer factureId;
  @Column(name="montant_paye", nullable=false, precision=18, scale=2) private BigDecimal montantPaye;
  @Column(name="date_paiement", nullable=false) private LocalDate datePaiement;
  @Column(name="mode_paiement", length=30) private String modePaiement;
  @Column(length=120) private String reference;
  @Column(columnDefinition="TEXT") private String note;
  @Column(name="created_at", nullable=false) private OffsetDateTime createdAt;
  protected PaiementFournisseurEntity() {}
  public PaiementFournisseurEntity(Integer factureId, BigDecimal montantPaye, LocalDate datePaiement, String modePaiement, String reference, String note, OffsetDateTime createdAt){
    this.factureId=factureId; this.montantPaye=montantPaye; this.datePaiement=datePaiement; this.modePaiement=modePaiement; this.reference=reference; this.note=note; this.createdAt=createdAt;
  }
  public Integer getId(){return id;} public Integer getFactureId(){return factureId;} public BigDecimal getMontantPaye(){return montantPaye;}
}
