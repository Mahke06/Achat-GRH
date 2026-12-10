package com.achat.backend.modules.achat.repository;
import java.util.List; import com.achat.backend.modules.achat.entity.PaiementFournisseurEntity; import org.springframework.data.jpa.repository.JpaRepository;
public interface PaiementFournisseurRepository extends JpaRepository<PaiementFournisseurEntity,Integer> {
  List<PaiementFournisseurEntity> findByFactureIdOrderByDatePaiementDesc(Integer factureId);
}
