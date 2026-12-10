package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.FactureFournisseurEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface FactureFournisseurRepository extends JpaRepository<FactureFournisseurEntity,Integer> {
    List<FactureFournisseurEntity> findByBonCommandeIdOrderByCreatedAtDesc(Integer bonCommandeId);
}
