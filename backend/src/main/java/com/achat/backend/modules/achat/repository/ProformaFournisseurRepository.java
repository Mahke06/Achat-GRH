package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.ProformaFournisseurEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ProformaFournisseurRepository extends JpaRepository<ProformaFournisseurEntity, Integer> {
    List<ProformaFournisseurEntity> findByDemandeAchatIdOrderByMontantTotalAsc(Integer demandeAchatId);
}
