package com.achat.backend.modules.achat.repository;
import java.util.List;
import java.util.Optional;
import com.achat.backend.modules.achat.entity.ReceptionEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface ReceptionRepository extends JpaRepository<ReceptionEntity, Integer> {
    List<ReceptionEntity> findByBonCommandeIdOrderByDateReceptionDesc(Integer bonCommandeId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReceptionEntity r where r.id = :id")
    Optional<ReceptionEntity> findByIdForUpdate(@Param("id") Integer id);
}
