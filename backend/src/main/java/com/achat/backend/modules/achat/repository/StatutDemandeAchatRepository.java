package com.achat.backend.modules.achat.repository;
import java.util.Optional;
import com.achat.backend.modules.achat.entity.StatutDemandeAchatEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface StatutDemandeAchatRepository extends JpaRepository<StatutDemandeAchatEntity, Integer> {
    Optional<StatutDemandeAchatEntity> findByCode(String code);
}
