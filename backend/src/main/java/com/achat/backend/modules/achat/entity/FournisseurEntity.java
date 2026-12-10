package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "fournisseurs")
public class FournisseurEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(nullable = false, unique = true, length = 30)
    private String code;
    @Column(nullable = false, length = 150)
    private String nom;
    @Column(length = 254)
    private String email;
    @Column(length = 40)
    private String telephone;
    @Column(columnDefinition = "TEXT")
    private String adresse;
    @Column(name = "conditions_paiement_defaut", length = 150)
    private String conditionsPaiementDefaut;
    @Column(nullable = false)
    private boolean actif = true;

    protected FournisseurEntity() { }
    public FournisseurEntity(String code, String nom, String email, String telephone, String adresse, String conditionsPaiementDefaut) {
        this.code = code; this.nom = nom; this.email = email; this.telephone = telephone; this.adresse = adresse; this.conditionsPaiementDefaut = conditionsPaiementDefaut;
    }
    public Integer getId() { return id; }
    public String getCode() { return code; }
    public String getNom() { return nom; }
    public String getEmail() { return email; }
    public String getTelephone() { return telephone; }
    public String getAdresse() { return adresse; }
    public String getConditionsPaiementDefaut() { return conditionsPaiementDefaut; }
    public boolean isActif() { return actif; }
}
