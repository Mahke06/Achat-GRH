package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.FournisseurEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface FournisseurRepository extends JpaRepository<FournisseurEntity, Integer> {
    List<FournisseurEntity> findByActifTrueOrderByNomAsc();
}
