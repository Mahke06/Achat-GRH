package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.ApprobationDemandeAchatEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ApprobationDemandeAchatRepository extends JpaRepository<ApprobationDemandeAchatEntity, Integer> {
    List<ApprobationDemandeAchatEntity> findByDemandeAchatIdOrderByDecidedAtAsc(Integer demandeAchatId);
}
