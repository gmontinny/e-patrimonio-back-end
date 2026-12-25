package br.com.gmontinny.infrastructure.persistence.integracao;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface RemessaTceRepository extends JpaRepository<RemessaTceEntity, Long> {
    List<RemessaTceEntity> findByEnteId(Long enteId);
}
