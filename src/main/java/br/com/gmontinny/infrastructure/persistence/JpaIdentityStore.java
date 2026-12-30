package br.com.gmontinny.infrastructure.persistence;

import br.com.gmontinny.application.identity.IdentityStore;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
@Transactional(readOnly = true)
public class JpaIdentityStore implements IdentityStore {

    private final EntityManager em;

    public JpaIdentityStore(EntityManager em) { this.em = em; }

    // --- Usuário ---

    @Override
    public Optional<UserRecord> findActiveUser(String cpf) {
        return em.createQuery("select u from AuthUserEntity u left join fetch u.role where u.cpf = :cpf", AuthUserEntity.class)
                .setParameter("cpf", cpf).getResultStream().findFirst().map(this::toUserRecord);
    }

    @Override
    public boolean lockActiveUser(String userId) {
        em.clear();
        var u = em.find(AuthUserEntity.class, userId);
        return u != null && u.active;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveUser(String id, String cpf, String nome, String email, String passwordHash, Integer roleId) {
        var u = new AuthUserEntity();
        u.id = id; u.cpf = cpf; u.nome = nome; u.email = email;
        u.passwordHash = passwordHash; u.active = true;
        u.dataCadastro = LocalDate.now();
        u.role = roleId != null ? em.getReference(AuthRoleEntity.class, roleId) : null;
        em.persist(u);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updatePassword(String userId, String passwordHash, int expectedVersion) {
        var u = em.find(AuthUserEntity.class, userId);
        if (u == null) throw new IllegalArgumentException("usuário não encontrado");
        if (u.version != expectedVersion) throw new OptimisticLockException();
        u.passwordHash = passwordHash;
        em.createQuery("update AuthRefreshTokenEntity t set t.revoked = true where t.userId = :uid")
                .setParameter("uid", userId).executeUpdate();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateStatus(String userId, boolean active, int expectedVersion) {
        var u = em.find(AuthUserEntity.class, userId);
        if (u == null) throw new IllegalArgumentException("usuário não encontrado");
        if (u.version != expectedVersion) throw new OptimisticLockException();
        u.active = active;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateUser(String userId, String nome, String email, String imagem, Integer roleId, int expectedVersion) {
        var u = em.find(AuthUserEntity.class, userId);
        if (u == null) throw new IllegalArgumentException("usuário não encontrado");
        if (u.version != expectedVersion) throw new OptimisticLockException();
        u.nome = nome; u.email = email; u.imagem = imagem;
        u.role = roleId != null ? em.getReference(AuthRoleEntity.class, roleId) : null;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateUserImagem(String userId, String imagem) {
        int updated = em.createQuery("update AuthUserEntity u set u.imagem = :img where u.id = :id")
                .setParameter("img", imagem)
                .setParameter("id", userId)
                .executeUpdate();
        if (updated == 0) throw new IllegalArgumentException("usuário não encontrado");
    }

    @Override
    public Optional<UserRecord> findUser(String userId) {
        return Optional.ofNullable(
                em.createQuery("select u from AuthUserEntity u left join fetch u.role where u.id = :id", AuthUserEntity.class)
                        .setParameter("id", userId).getResultStream().findFirst().orElse(null))
                .map(this::toUserRecord);
    }

    @Override
    public List<UserRecord> findAllUsers() {
        return em.createQuery("select u from AuthUserEntity u left join fetch u.role order by u.nome", AuthUserEntity.class)
                .getResultList().stream().map(this::toUserRecord).toList();
    }

    private UserRecord toUserRecord(AuthUserEntity u) {
        return new UserRecord(u.id, u.cpf, u.nome, u.email, u.imagem, u.dataCadastro,
                u.passwordHash, u.active,
                u.role != null ? u.role.id : null,
                u.role != null ? u.role.nome : null,
                (int) u.version);
    }

    // --- Refresh Token ---

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveRefresh(String tokenHash, String userId, Instant expiresAt) {
        var t = new AuthRefreshTokenEntity();
        t.tokenHash = tokenHash; t.userId = userId; t.expiresAt = expiresAt; t.revoked = false;
        em.persist(t);
    }

    @Override
    public Optional<String> findRefreshOwner(String tokenHash) {
        em.clear();
        return Optional.ofNullable(em.find(AuthRefreshTokenEntity.class, tokenHash))
                .filter(t -> !t.revoked && t.expiresAt.isAfter(Instant.now()))
                .map(t -> t.userId);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean consumeRefresh(String tokenHash, Instant now) {
        var t = em.find(AuthRefreshTokenEntity.class, tokenHash);
        if (t == null || t.revoked || t.expiresAt.isBefore(now)) return false;
        t.revoked = true;
        return true;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeRefresh(String tokenHash) {
        var t = em.find(AuthRefreshTokenEntity.class, tokenHash);
        if (t != null) t.revoked = true;
    }

    // --- Role ---

    @Override
    public Optional<RoleRecord> findRole(Integer id) {
        return Optional.ofNullable(em.find(AuthRoleEntity.class, id)).map(this::toRoleRecord);
    }

    @Override
    public Optional<RoleRecord> findRoleByNome(String nome) {
        return em.createQuery("select r from AuthRoleEntity r where upper(r.nome) = upper(:nome)", AuthRoleEntity.class)
                .setParameter("nome", nome).getResultStream().findFirst().map(this::toRoleRecord);
    }

    @Override
    public List<RoleRecord> findAllRoles() {
        return em.createQuery("select r from AuthRoleEntity r order by r.nome", AuthRoleEntity.class)
                .getResultList().stream().map(this::toRoleRecord).toList();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Integer saveRole(String nome, String descricao) {
        var r = new AuthRoleEntity();
        r.nome = nome; r.descricao = descricao;
        em.persist(r);
        em.flush();
        return r.id;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateRole(Integer id, String nome, String descricao, int expectedVersion) {
        var r = em.find(AuthRoleEntity.class, id);
        if (r == null) throw new IllegalArgumentException("role não encontrada");
        if (r.version != expectedVersion) throw new OptimisticLockException();
        r.nome = nome; r.descricao = descricao;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deleteRole(Integer id, int expectedVersion) {
        var r = em.find(AuthRoleEntity.class, id);
        if (r == null) throw new IllegalArgumentException("role não encontrada");
        if (r.version != expectedVersion) throw new OptimisticLockException();
        em.remove(r);
    }

    private RoleRecord toRoleRecord(AuthRoleEntity r) {
        return new RoleRecord(r.id, r.nome, r.descricao, (int) r.version);
    }

    // --- Recurso ---

    @Override
    public Optional<RecursoRecord> findRecurso(Integer id) {
        return Optional.ofNullable(em.find(AuthRecursoEntity.class, id)).map(this::toRecursoRecord);
    }

    @Override
    public Optional<RecursoRecord> findRecursoByNome(String nome) {
        return em.createQuery("select r from AuthRecursoEntity r where upper(r.nome) = upper(:nome)", AuthRecursoEntity.class)
                .setParameter("nome", nome).getResultStream().findFirst().map(this::toRecursoRecord);
    }

    @Override
    public List<RecursoRecord> findAllRecursos() {
        return em.createQuery("select r from AuthRecursoEntity r order by r.ordem, r.nome", AuthRecursoEntity.class)
                .getResultList().stream().map(this::toRecursoRecord).toList();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Integer saveRecurso(String nome, String descricao, int ordem, String icone, String url) {
        var r = new AuthRecursoEntity();
        r.nome = nome; r.descricao = descricao; r.ordem = ordem; r.icone = icone; r.url = url;
        em.persist(r);
        em.flush();
        return r.id;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateRecurso(Integer id, String nome, String descricao, int ordem, String icone, String url, int expectedVersion) {
        var r = em.find(AuthRecursoEntity.class, id);
        if (r == null) throw new IllegalArgumentException("recurso não encontrado");
        if (r.version != expectedVersion) throw new OptimisticLockException();
        r.nome = nome; r.descricao = descricao; r.ordem = ordem; r.icone = icone; r.url = url;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deleteRecurso(Integer id, int expectedVersion) {
        var r = em.find(AuthRecursoEntity.class, id);
        if (r == null) throw new IllegalArgumentException("recurso não encontrado");
        if (r.version != expectedVersion) throw new OptimisticLockException();
        em.remove(r);
    }

    private RecursoRecord toRecursoRecord(AuthRecursoEntity r) {
        return new RecursoRecord(r.id, r.nome, r.descricao, r.ordem, r.icone, r.url, (int) r.version);
    }

    // --- Permissão ---

    @Override
    public Optional<PermissaoRecord> findPermissao(String userId, Integer recursoId) {
        em.clear();
        return Optional.ofNullable(
                em.find(AuthPermissionEntity.class, new AuthPermissionEntity.PK(userId, recursoId)))
                .map(p -> toPermissaoRecord(p, recursoId));
    }

    @Override
    public List<PermissaoRecord> findPermissoesByUser(String userId) {
        return em.createQuery(
                "select p from AuthPermissionEntity p join AuthRecursoEntity r on r.id = p.recursoId " +
                "where p.userId = :uid order by r.ordem", AuthPermissionEntity.class)
                .setParameter("uid", userId).getResultList()
                .stream().map(p -> toPermissaoRecord(p, p.recursoId)).toList();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void savePermissao(String userId, Integer recursoId, boolean inserir, boolean consultar, boolean alterar, boolean excluir) {
        var existing = em.find(AuthPermissionEntity.class, new AuthPermissionEntity.PK(userId, recursoId));
        if (existing != null) {
            existing.podeInserir = inserir; existing.podeConsultar = consultar;
            existing.podeAlterar = alterar; existing.podeExcluir = excluir;
        } else {
            var p = new AuthPermissionEntity();
            p.userId = userId; p.recursoId = recursoId;
            p.podeInserir = inserir; p.podeConsultar = consultar;
            p.podeAlterar = alterar; p.podeExcluir = excluir;
            em.persist(p);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updatePermissao(String userId, Integer recursoId, boolean inserir, boolean consultar, boolean alterar, boolean excluir, int expectedVersion) {
        var p = em.find(AuthPermissionEntity.class, new AuthPermissionEntity.PK(userId, recursoId));
        if (p == null) throw new IllegalArgumentException("permissão não encontrada");
        if (p.version != expectedVersion) throw new OptimisticLockException();
        p.podeInserir = inserir; p.podeConsultar = consultar;
        p.podeAlterar = alterar; p.podeExcluir = excluir;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deletePermissao(String userId, Integer recursoId, int expectedVersion) {
        var p = em.find(AuthPermissionEntity.class, new AuthPermissionEntity.PK(userId, recursoId));
        if (p == null) throw new IllegalArgumentException("permissão não encontrada");
        if (p.version != expectedVersion) throw new OptimisticLockException();
        em.remove(p);
    }

    private PermissaoRecord toPermissaoRecord(AuthPermissionEntity p, Integer recursoId) {
        var recurso = em.find(AuthRecursoEntity.class, recursoId);
        return new PermissaoRecord(p.userId, p.recursoId,
                recurso != null ? recurso.nome : null,
                p.podeInserir, p.podeConsultar, p.podeAlterar, p.podeExcluir, (int) p.version);
    }
}
