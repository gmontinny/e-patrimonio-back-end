package br.com.gmontinny.infrastructure.persistence.patrimonio;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BemAnexoRepository extends JpaRepository<BemAnexoEntity, Long> {

    List<BemAnexoEntity> findByBemIdOrderByUploadedAtAsc(String bemId);

    boolean existsByBemIdAndTipoAnexo(String bemId, String tipoAnexo);
}
