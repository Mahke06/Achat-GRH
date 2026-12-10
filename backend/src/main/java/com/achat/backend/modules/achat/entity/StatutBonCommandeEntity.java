package com.achat.backend.modules.achat.entity;
import jakarta.persistence.*;
@Entity @Table(name = "statuts_bon_commande")
public class StatutBonCommandeEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Integer id;
    @Column(nullable=false, unique=true, length=30) private String code;
    @Column(nullable=false, length=100) private String libelle;
    protected StatutBonCommandeEntity() {}
    public Integer getId(){return id;} public String getCode(){return code;} public String getLibelle(){return libelle;}
}
