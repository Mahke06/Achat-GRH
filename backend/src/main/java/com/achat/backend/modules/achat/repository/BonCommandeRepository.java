package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.BonCommandeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface BonCommandeRepository extends JpaRepository<BonCommandeEntity, Integer> {
    List<BonCommandeEntity> findAllByOrderByCreatedAtDesc();
    List<BonCommandeEntity> findByDemandeAchatIdOrderByCreatedAtDesc(Integer demandeAchatId);
}
