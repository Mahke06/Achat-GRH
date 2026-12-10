package com.achat.backend.modules.achat.repository;
import java.util.List;
import com.achat.backend.modules.achat.entity.ArticleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ArticleRepository extends JpaRepository<ArticleEntity, Integer> {
    List<ArticleEntity> findByActifTrueOrderByLibelleAsc();
}
