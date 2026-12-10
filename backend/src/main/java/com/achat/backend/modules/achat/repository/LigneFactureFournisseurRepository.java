package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.LigneFactureFournisseurEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface LigneFactureFournisseurRepository extends JpaRepository<LigneFactureFournisseurEntity,Integer> {
    List<LigneFactureFournisseurEntity> findByFactureId(Integer factureId);
    List<LigneFactureFournisseurEntity> findByLigneBonCommandeId(Integer ligneBonCommandeId);
}
