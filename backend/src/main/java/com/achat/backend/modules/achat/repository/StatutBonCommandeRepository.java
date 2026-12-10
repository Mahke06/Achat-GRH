package com.achat.backend.modules.achat.repository;
import java.util.Optional;
import com.achat.backend.modules.achat.entity.StatutBonCommandeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface StatutBonCommandeRepository extends JpaRepository<StatutBonCommandeEntity,Integer> {
    Optional<StatutBonCommandeEntity> findByCode(String code);
}
