package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.LigneBonCommandeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface LigneBonCommandeRepository extends JpaRepository<LigneBonCommandeEntity, Integer> {
    List<LigneBonCommandeEntity> findByBonCommandeIdOrderByIdAsc(Integer bonCommandeId);
}
