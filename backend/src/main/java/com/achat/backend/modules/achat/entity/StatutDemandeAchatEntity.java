package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "statuts_demande_achat")
public class StatutDemandeAchatEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(nullable = false, unique = true, length = 30)
    private String code;
    @Column(nullable = false, length = 100)
    private String libelle;
    protected StatutDemandeAchatEntity() { }
    public Integer getId() { return id; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
}
