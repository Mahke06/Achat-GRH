package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.DemandeAchatEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface DemandeAchatRepository extends JpaRepository<DemandeAchatEntity, Integer> {
    List<DemandeAchatEntity> findByDemandeurIdOrderByCreatedAtDesc(Integer demandeurId);
    List<DemandeAchatEntity> findAllByOrderByCreatedAtDesc();
}
