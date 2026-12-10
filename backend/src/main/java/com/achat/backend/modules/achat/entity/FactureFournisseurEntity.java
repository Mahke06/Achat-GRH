package com.achat.backend.modules.achat.entity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
@Entity @Table(name="factures_fournisseur")
public class FactureFournisseurEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Integer id;
    @Column(name="numero_facture", nullable=false, length=80) private String numeroFacture;
    @Column(name="fournisseur_id", nullable=false) private Integer fournisseurId;
    @Column(name="bon_commande_id", nullable=false) private Integer bonCommandeId;
    @Column(name="date_facture", nullable=false) private LocalDate dateFacture;
    @Column(name="montant_total", nullable=false, precision=18, scale=2) private BigDecimal montantTotal;
    @Column(nullable=false, length=30) private String statut = "SAISIE";
    @Column(name="motif_blocage", columnDefinition="TEXT") private String motifBlocage;
    @Column(name="created_at", nullable=false) private OffsetDateTime createdAt;
    protected FactureFournisseurEntity() {}
    public FactureFournisseurEntity(String numeroFacture,Integer fournisseurId,Integer bonCommandeId,LocalDate dateFacture,BigDecimal montantTotal,OffsetDateTime createdAt){
        this.numeroFacture=numeroFacture; this.fournisseurId=fournisseurId; this.bonCommandeId=bonCommandeId; this.dateFacture=dateFacture; this.montantTotal=montantTotal; this.createdAt=createdAt;
    }
    public Integer getId(){return id;} public String getNumeroFacture(){return numeroFacture;} public Integer getFournisseurId(){return fournisseurId;}
    public Integer getBonCommandeId(){return bonCommandeId;} public LocalDate getDateFacture(){return dateFacture;} public BigDecimal getMontantTotal(){return montantTotal;}
    public String getStatut(){return statut;} public void setStatut(String statut){this.statut=statut;} public String getMotifBlocage(){return motifBlocage;} public void setMotifBlocage(String m){this.motifBlocage=m;}
}
