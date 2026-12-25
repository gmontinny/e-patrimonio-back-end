package br.com.gmontinny.infrastructure.persistence.integracao;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface MapeamentoDominioTceRepository extends JpaRepository<MapeamentoDominioTceEntity, Long> {
    Optional<MapeamentoDominioTceEntity> findByTceCodigoAndLayoutVersaoAndEnumInterno(
            String tceCodigo, String layoutVersao, String enumInterno);
    List<MapeamentoDominioTceEntity> findByTceCodigoAndLayoutVersao(String tceCodigo, String layoutVersao);
}
