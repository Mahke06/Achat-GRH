package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.LigneReceptionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface LigneReceptionRepository extends JpaRepository<LigneReceptionEntity, Integer> {
    List<LigneReceptionEntity> findByReceptionIdOrderByIdAsc(Integer receptionId);
}
