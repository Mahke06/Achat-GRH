package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.LigneProformaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface LigneProformaRepository extends JpaRepository<LigneProformaEntity, Integer> {
    List<LigneProformaEntity> findByProformaId(Integer proformaId);
}
