package com.achat.backend.modules.achat.entity;
import jakarta.persistence.*;
import java.math.BigDecimal;
@Entity @Table(name="lignes_facture_fournisseur")
public class LigneFactureFournisseurEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Integer id;
    @Column(name="facture_id", nullable=false) private Integer factureId;
    @Column(name="ligne_bon_commande_id", nullable=false) private Integer ligneBonCommandeId;
    @Column(name="article_id", nullable=false) private Integer articleId;
    @Column(name="quantite_facturee", nullable=false, precision=18, scale=3) private BigDecimal quantiteFacturee;
    @Column(name="prix_unitaire", nullable=false, precision=18, scale=2) private BigDecimal prixUnitaire;
    @Column(name="montant_ligne", nullable=false, precision=18, scale=2) private BigDecimal montantLigne;
    protected LigneFactureFournisseurEntity() {}
    public LigneFactureFournisseurEntity(Integer factureId,Integer ligneBonCommandeId,Integer articleId,BigDecimal quantiteFacturee,BigDecimal prixUnitaire,BigDecimal montantLigne){
        this.factureId=factureId; this.ligneBonCommandeId=ligneBonCommandeId; this.articleId=articleId; this.quantiteFacturee=quantiteFacturee; this.prixUnitaire=prixUnitaire; this.montantLigne=montantLigne;
    }
    public Integer getId(){return id;} public Integer getLigneBonCommandeId(){return ligneBonCommandeId;} public BigDecimal getQuantiteFacturee(){return quantiteFacturee;} public BigDecimal getPrixUnitaire(){return prixUnitaire;}
}
