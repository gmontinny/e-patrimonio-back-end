package br.com.gmontinny.application.catalogo;

import br.com.gmontinny.domain.catalogo.*;

import java.util.List;
import java.util.Optional;

public interface CatalogoStore {

    // Grupo
    List<Grupo> findAllGrupos();
    Optional<Grupo> findGrupo(Long id);
    Long saveGrupo(Grupo grupo);
    void updateGrupo(Long id, String descricao, int expectedVersion);
    void deleteGrupo(Long id, int expectedVersion);

    // Subgrupo
    List<Subgrupo> findAllSubgrupos();
    Optional<Subgrupo> findSubgrupo(Long id);
    Long saveSubgrupo(Subgrupo subgrupo);
    void updateSubgrupo(Long id, String descricao, int expectedVersion);
    void deleteSubgrupo(Long id, int expectedVersion);

    // Marca
    List<Marca> findAllMarcas();
    Optional<Marca> findMarca(Long id);
    Long saveMarca(Marca marca);
    void updateMarca(Long id, String descricao, int expectedVersion);
    void deleteMarca(Long id, int expectedVersion);

    // Secretaria
    List<Secretaria> findAllSecretarias();
    Optional<Secretaria> findSecretaria(Long id);
    Long saveSecretaria(Secretaria secretaria);
    void updateSecretaria(Long id, String descricao, String sigla, int expectedVersion);
    default void updateSecretaria(Long id, String descricao, int expectedVersion) {
        updateSecretaria(id, descricao, null, expectedVersion);
    }
    void deleteSecretaria(Long id, int expectedVersion);

    // Setor
    List<Setor> findAllSetores();
    Optional<Setor> findSetor(Long id);
    Long saveSetor(Setor setor);
    void updateSetor(Long id, String descricao, int expectedVersion);
    void deleteSetor(Long id, int expectedVersion);

    // Material
    List<Material> findAllMateriais();
    Optional<Material> findMaterial(Long id);
    Long saveMaterial(Material material);
    void updateMaterial(Long id, String descricao, int expectedVersion);
    void deleteMaterial(Long id, int expectedVersion);

    // Modelo
    List<Modelo> findAllModelos();
    Optional<Modelo> findModelo(Long id);
    Long saveModelo(Modelo modelo);
    void updateModelo(Long id, String descricao, int expectedVersion);
    void deleteModelo(Long id, int expectedVersion);

    // Local
    List<Local> findAllLocais();
    Optional<Local> findLocal(Long id);
    Long saveLocal(Local local);
    void updateLocal(Long id, String descricao, int expectedVersion);
    void updateLocalCoordenada(Long id, Double lat, Double lon, int expectedVersion);
    void deleteLocal(Long id, int expectedVersion);

    // Fornecedor
    List<Fornecedor> findAllFornecedores();
    Optional<Fornecedor> findFornecedor(Long id);
    Long saveFornecedor(Fornecedor fornecedor);
    void updateFornecedor(Long id, Fornecedor fornecedor, int expectedVersion);
    void deleteFornecedor(Long id, int expectedVersion);
}
