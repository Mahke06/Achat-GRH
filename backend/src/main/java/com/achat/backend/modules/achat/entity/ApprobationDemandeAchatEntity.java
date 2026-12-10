package com.achat.backend.modules.achat.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "approbations_demande_achat")
public class ApprobationDemandeAchatEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "demande_achat_id", nullable = false)
    private Integer demandeAchatId;
    @Column(name = "niveau_code", nullable = false, length = 20)
    private String niveauCode;
    @Column(name = "approbateur_id", nullable = false)
    private Integer approbateurId;
    @Column(nullable = false, length = 20)
    private String decision;
    @Column(columnDefinition = "TEXT")
    private String commentaire;
    @Column(name = "decided_at", nullable = false)
    private OffsetDateTime decidedAt;

    protected ApprobationDemandeAchatEntity() {}
    public ApprobationDemandeAchatEntity(Integer demandeAchatId, String niveauCode, Integer approbateurId, String decision, String commentaire, OffsetDateTime decidedAt) {
        this.demandeAchatId = demandeAchatId; this.niveauCode = niveauCode; this.approbateurId = approbateurId;
        this.decision = decision; this.commentaire = commentaire; this.decidedAt = decidedAt;
    }
    public Integer getId() { return id; }
    public String getNiveauCode() { return niveauCode; }
    public String getDecision() { return decision; }
    public String getCommentaire() { return commentaire; }
    public OffsetDateTime getDecidedAt() { return decidedAt; }
}
