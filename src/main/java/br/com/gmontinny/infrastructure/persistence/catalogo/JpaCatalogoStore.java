package br.com.gmontinny.infrastructure.persistence.catalogo;

import br.com.gmontinny.application.catalogo.CatalogoStore;
import br.com.gmontinny.domain.catalogo.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
@Transactional
public class JpaCatalogoStore implements CatalogoStore {

    private final EntityManager em;
    private volatile Boolean postgresCache;

    public JpaCatalogoStore(EntityManager em) { this.em = em; }

    private boolean isPostgreSql() {
        Boolean cached = postgresCache;
        if (cached != null) return cached;
        boolean pg = em.unwrap(org.hibernate.Session.class).doReturningWork(conn ->
                conn.getMetaData().getDatabaseProductName().toLowerCase().contains("postgresql"));
        postgresCache = pg;
        return pg;
    }

    private void syncLocalGeom(Long id, Double lat, Double lon) {
        if (!isPostgreSql()) return;
        if (lat != null && lon != null) {
            em.createNativeQuery(
                    "UPDATE catalogo_local SET geom = ST_SetSRID(ST_MakePoint(:lon, :lat), 4326) WHERE id = :id")
                    .setParameter("lon", lon).setParameter("lat", lat).setParameter("id", id)
                    .executeUpdate();
        } else {
            em.createNativeQuery("UPDATE catalogo_local SET geom = NULL WHERE id = :id")
                    .setParameter("id", id).executeUpdate();
        }
    }

    // --- Grupo ---

    @Override
    public List<Grupo> findAllGrupos() {
        return em.createQuery("select g from GrupoEntity g", GrupoEntity.class)
                .getResultList().stream()
                .map(e -> new Grupo(e.id, (int) e.version, e.descricao)).toList();
    }

    @Override
    public Optional<Grupo> findGrupo(Long id) {
        return Optional.ofNullable(em.find(GrupoEntity.class, id))
                .map(e -> new Grupo(e.id, (int) e.version, e.descricao));
    }

    @Override
    public Long saveGrupo(Grupo grupo) {
        var e = new GrupoEntity();
        e.descricao = grupo.getDescricao();
        em.persist(e); em.flush();
        return e.id;
    }

    @Override
    public void updateGrupo(Long id, String descricao, int expectedVersion) {
        var e = require(em.find(GrupoEntity.class, id), "grupo");
        checkVersion(e.version, expectedVersion);
        e.descricao = descricao;
    }

    @Override
    public void deleteGrupo(Long id, int expectedVersion) {
        var e = require(em.find(GrupoEntity.class, id), "grupo");
        checkVersion(e.version, expectedVersion);
        em.remove(e);
    }

    // --- Subgrupo ---

    @Override
    public List<Subgrupo> findAllSubgrupos() {
        return em.createQuery("select s from SubgrupoEntity s", SubgrupoEntity.class)
                .getResultList().stream()
                .map(e -> new Subgrupo(e.id, (int) e.version, e.descricao, e.grupoId)).toList();
    }

    @Override
    public Optional<Subgrupo> findSubgrupo(Long id) {
        return Optional.ofNullable(em.find(SubgrupoEntity.class, id))
                .map(e -> new Subgrupo(e.id, (int) e.version, e.descricao, e.grupoId));
    }

    @Override
    public Long saveSubgrupo(Subgrupo subgrupo) {
        var e = new SubgrupoEntity();
        e.descricao = subgrupo.getDescricao();
        e.grupoId = subgrupo.getGrupoId();
        em.persist(e); em.flush();
        return e.id;
    }

    @Override
    public void updateSubgrupo(Long id, String descricao, int expectedVersion) {
        var e = require(em.find(SubgrupoEntity.class, id), "subgrupo");
        checkVersion(e.version, expectedVersion);
        e.descricao = descricao;
    }

    @Override
    public void deleteSubgrupo(Long id, int expectedVersion) {
        var e = require(em.find(SubgrupoEntity.class, id), "subgrupo");
        checkVersion(e.version, expectedVersion);
        em.remove(e);
    }

    // --- Marca ---

    @Override
    public List<Marca> findAllMarcas() {
        return em.createQuery("select m from MarcaEntity m", MarcaEntity.class)
                .getResultList().stream()
                .map(e -> new Marca(e.id, (int) e.version, e.descricao)).toList();
    }

    @Override
    public Optional<Marca> findMarca(Long id) {
        return Optional.ofNullable(em.find(MarcaEntity.class, id))
                .map(e -> new Marca(e.id, (int) e.version, e.descricao));
    }

    @Override
    public Long saveMarca(Marca marca) {
        var e = new MarcaEntity();
        e.descricao = marca.getDescricao();
        em.persist(e); em.flush();
        return e.id;
    }

    @Override
    public void updateMarca(Long id, String descricao, int expectedVersion) {
        var e = require(em.find(MarcaEntity.class, id), "marca");
        checkVersion(e.version, expectedVersion);
        e.descricao = descricao;
    }

    @Override
    public void deleteMarca(Long id, int expectedVersion) {
        var e = require(em.find(MarcaEntity.class, id), "marca");
        checkVersion(e.version, expectedVersion);
        em.remove(e);
    }

    // --- Secretaria ---

    @Override
    public List<Secretaria> findAllSecretarias() {
        return em.createQuery("select s from SecretariaEntity s", SecretariaEntity.class)
                .getResultList().stream()
                .map(e -> new Secretaria(e.id, (int) e.version, e.descricao, e.sigla, e.unidadeGestoraId)).toList();
    }

    @Override
    public List<Secretaria> findSecretariasByUg(Long unidadeGestoraId) {
        return em.createQuery("select s from SecretariaEntity s where s.unidadeGestoraId = :ugId", SecretariaEntity.class)
                .setParameter("ugId", unidadeGestoraId)
                .getResultList().stream()
                .map(e -> new Secretaria(e.id, (int) e.version, e.descricao, e.sigla, e.unidadeGestoraId)).toList();
    }

    @Override
    public Optional<Secretaria> findSecretaria(Long id) {
        return Optional.ofNullable(em.find(SecretariaEntity.class, id))
                .map(e -> new Secretaria(e.id, (int) e.version, e.descricao, e.sigla, e.unidadeGestoraId));
    }

    @Override
    public Long saveSecretaria(Secretaria secretaria) {
        var e = new SecretariaEntity();
        e.descricao = secretaria.getDescricao();
        e.sigla = secretaria.getSigla();
        e.unidadeGestoraId = secretaria.getUnidadeGestoraId();
        em.persist(e); em.flush();
        return e.id;
    }

    @Override
    public void updateSecretaria(Long id, String descricao, String sigla, Long unidadeGestoraId, int expectedVersion) {
        var e = require(em.find(SecretariaEntity.class, id), "secretaria");
        checkVersion(e.version, expectedVersion);
        e.descricao = descricao;
        e.sigla = sigla;
        e.unidadeGestoraId = unidadeGestoraId;
    }

    @Override
    public void deleteSecretaria(Long id, int expectedVersion) {
        var e = require(em.find(SecretariaEntity.class, id), "secretaria");
        checkVersion(e.version, expectedVersion);
        em.remove(e);
    }

    // --- Setor ---

    @Override
    public List<Setor> findAllSetores() {
        return em.createQuery("select s from SetorEntity s", SetorEntity.class)
                .getResultList().stream()
                .map(e -> new Setor(e.id, (int) e.version, e.descricao, e.secretariaId)).toList();
    }

    @Override
    public List<Setor> findSetoresBySecretaria(Long secretariaId) {
        return em.createQuery("select s from SetorEntity s where s.secretariaId = :secId", SetorEntity.class)
                .setParameter("secId", secretariaId)
                .getResultList().stream()
                .map(e -> new Setor(e.id, (int) e.version, e.descricao, e.secretariaId)).toList();
    }

    @Override
    public Optional<Setor> findSetor(Long id) {
        return Optional.ofNullable(em.find(SetorEntity.class, id))
                .map(e -> new Setor(e.id, (int) e.version, e.descricao, e.secretariaId));
    }

    @Override
    public Long saveSetor(Setor setor) {
        var e = new SetorEntity();
        e.descricao = setor.getDescricao();
        e.secretariaId = setor.getSecretariaId();
        em.persist(e); em.flush();
        return e.id;
    }

    @Override
    public void updateSetor(Long id, String descricao, Long secretariaId, int expectedVersion) {
        var e = require(em.find(SetorEntity.class, id), "setor");
        checkVersion(e.version, expectedVersion);
        e.descricao = descricao;
        e.secretariaId = secretariaId;
    }

    @Override
    public void deleteSetor(Long id, int expectedVersion) {
        var e = require(em.find(SetorEntity.class, id), "setor");
        checkVersion(e.version, expectedVersion);
        em.remove(e);
    }

    // --- Material ---

    @Override
    public List<Material> findAllMateriais() {
        return em.createQuery("select m from MaterialEntity m", MaterialEntity.class)
                .getResultList().stream()
                .map(e -> new Material(e.id, (int) e.version, e.descricao, e.subgrupoId)).toList();
    }

    @Override
    public Optional<Material> findMaterial(Long id) {
        return Optional.ofNullable(em.find(MaterialEntity.class, id))
                .map(e -> new Material(e.id, (int) e.version, e.descricao, e.subgrupoId));
    }

    @Override
    public Long saveMaterial(Material material) {
        var e = new MaterialEntity();
        e.descricao = material.getDescricao();
        e.subgrupoId = material.getSubgrupoId();
        em.persist(e); em.flush();
        return e.id;
    }

    @Override
    public void updateMaterial(Long id, String descricao, int expectedVersion) {
        var e = require(em.find(MaterialEntity.class, id), "material");
        checkVersion(e.version, expectedVersion);
        e.descricao = descricao;
    }

    @Override
    public void deleteMaterial(Long id, int expectedVersion) {
        var e = require(em.find(MaterialEntity.class, id), "material");
        checkVersion(e.version, expectedVersion);
        em.remove(e);
    }

    // --- Modelo ---

    @Override
    public List<Modelo> findAllModelos() {
        return em.createQuery("select m from ModeloEntity m", ModeloEntity.class)
                .getResultList().stream()
                .map(e -> new Modelo(e.id, (int) e.version, e.descricao, e.marcaId)).toList();
    }

    @Override
    public Optional<Modelo> findModelo(Long id) {
        return Optional.ofNullable(em.find(ModeloEntity.class, id))
                .map(e -> new Modelo(e.id, (int) e.version, e.descricao, e.marcaId));
    }

    @Override
    public Long saveModelo(Modelo modelo) {
        var e = new ModeloEntity();
        e.descricao = modelo.getDescricao();
        e.marcaId = modelo.getMarcaId();
        em.persist(e); em.flush();
        return e.id;
    }

    @Override
    public void updateModelo(Long id, String descricao, int expectedVersion) {
        var e = require(em.find(ModeloEntity.class, id), "modelo");
        checkVersion(e.version, expectedVersion);
        e.descricao = descricao;
    }

    @Override
    public void deleteModelo(Long id, int expectedVersion) {
        var e = require(em.find(ModeloEntity.class, id), "modelo");
        checkVersion(e.version, expectedVersion);
        em.remove(e);
    }

    // --- Local ---

    @Override
    public List<Local> findAllLocais() {
        return em.createQuery("select l from LocalEntity l", LocalEntity.class)
                .getResultList().stream()
                .map(this::toLocal).toList();
    }

    @Override
    public List<Local> findLocaisBySetor(Long setorId) {
        return em.createQuery("select l from LocalEntity l where l.setorId = :setorId", LocalEntity.class)
                .setParameter("setorId", setorId)
                .getResultList().stream()
                .map(this::toLocal).toList();
    }

    @Override
    public Optional<Local> findLocal(Long id) {
        return Optional.ofNullable(em.find(LocalEntity.class, id)).map(this::toLocal);
    }

    @Override
    public Long saveLocal(Local local) {
        var e = new LocalEntity();
        e.descricao = local.getDescricao();
        e.setorId = local.getSetorId();
        if (local.getCoordenada() != null) {
            e.coordenadaLat = local.getCoordenada().latitude();
            e.coordenadaLon = local.getCoordenada().longitude();
        }
        em.persist(e); em.flush();
        syncLocalGeom(e.id, e.coordenadaLat, e.coordenadaLon);
        return e.id;
    }

    @Override
    public void updateLocal(Long id, String descricao, int expectedVersion) {
        var e = require(em.find(LocalEntity.class, id), "local");
        checkVersion(e.version, expectedVersion);
        e.descricao = descricao;
    }

    @Override
    public void updateLocalCoordenada(Long id, Double lat, Double lon, int expectedVersion) {
        var e = require(em.find(LocalEntity.class, id), "local");
        checkVersion(e.version, expectedVersion);
        e.coordenadaLat = lat;
        e.coordenadaLon = lon;
        em.flush();
        syncLocalGeom(id, lat, lon);
    }

    @Override
    public void deleteLocal(Long id, int expectedVersion) {
        var e = require(em.find(LocalEntity.class, id), "local");
        checkVersion(e.version, expectedVersion);
        em.remove(e);
    }

    private Local toLocal(LocalEntity e) {
        var coord = (e.coordenadaLat != null && e.coordenadaLon != null)
                ? new br.com.gmontinny.domain.catalogo.CoordenadaGeografica(e.coordenadaLat, e.coordenadaLon)
                : null;
        return new Local(e.id, (int) e.version, e.descricao, e.setorId, coord);
    }

    // --- Fornecedor ---

    @Override
    public List<Fornecedor> findAllFornecedores() {
        return em.createQuery("select f from FornecedorEntity f", FornecedorEntity.class)
                .getResultList().stream().map(this::toFornecedor).toList();
    }

    @Override
    public Optional<Fornecedor> findFornecedor(Long id) {
        return Optional.ofNullable(em.find(FornecedorEntity.class, id)).map(this::toFornecedor);
    }

    @Override
    public Long saveFornecedor(Fornecedor f) {
        var e = new FornecedorEntity();
        copyToEntity(f, e);
        em.persist(e); em.flush();
        return e.id;
    }

    @Override
    public void updateFornecedor(Long id, Fornecedor f, int expectedVersion) {
        var e = require(em.find(FornecedorEntity.class, id), "fornecedor");
        checkVersion(e.version, expectedVersion);
        copyToEntity(f, e);
    }

    @Override
    public void deleteFornecedor(Long id, int expectedVersion) {
        var e = require(em.find(FornecedorEntity.class, id), "fornecedor");
        checkVersion(e.version, expectedVersion);
        em.remove(e);
    }

    private Fornecedor toFornecedor(FornecedorEntity e) {
        return new Fornecedor(e.id, (int) e.version, e.razaoSocial, e.nomeFantasia, e.cnpj,
                e.email, e.telefone, e.celular, e.contato, e.endereco, e.bairro);
    }

    private void copyToEntity(Fornecedor f, FornecedorEntity e) {
        e.razaoSocial = f.getRazaoSocial();
        e.nomeFantasia = f.getNomeFantasia();
        e.cnpj = f.getCnpj();
        e.email = f.getEmail();
        e.telefone = f.getTelefone();
        e.celular = f.getCelular();
        e.contato = f.getContato();
        e.endereco = f.getEndereco();
        e.bairro = f.getBairro();
    }

    // --- Helpers ---

    private static <T> T require(T entity, String nome) {
        if (entity == null) throw new IllegalArgumentException(nome + " não encontrado");
        return entity;
    }

    private static void checkVersion(long atual, int esperada) {
        if (atual != esperada) throw new OptimisticLockException();
    }
}
