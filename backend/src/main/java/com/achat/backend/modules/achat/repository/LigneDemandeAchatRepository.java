package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.LigneDemandeAchatEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface LigneDemandeAchatRepository extends JpaRepository<LigneDemandeAchatEntity, Integer> {
    List<LigneDemandeAchatEntity> findByDemandeAchatIdOrderByIdAsc(Integer demandeAchatId);
}
