package br.com.gmontinny.application.identity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface IdentityStore {

    // --- Usuário ---
    Optional<UserRecord> findActiveUser(String cpf);
    boolean lockActiveUser(String userId);
    void saveUser(String id, String cpf, String nome, String email, String passwordHash, Integer roleId);
    void updatePassword(String userId, String passwordHash, int expectedVersion);
    void updateStatus(String userId, boolean active, int expectedVersion);
    void updateUser(String userId, String nome, String email, String imagem, Integer roleId, int expectedVersion);
    void updateUserImagem(String userId, String imagem);
    Optional<UserRecord> findUser(String userId);
    List<UserRecord> findAllUsers();

    // --- Refresh Token ---
    void saveRefresh(String tokenHash, String userId, Instant expiresAt);
    Optional<String> findRefreshOwner(String tokenHash);
    boolean consumeRefresh(String tokenHash, Instant now);
    void revokeRefresh(String tokenHash);

    // --- Role ---
    Optional<RoleRecord> findRole(Integer id);
    Optional<RoleRecord> findRoleByNome(String nome);
    List<RoleRecord> findAllRoles();
    Integer saveRole(String nome, String descricao);
    void updateRole(Integer id, String nome, String descricao, int expectedVersion);
    void deleteRole(Integer id, int expectedVersion);

    // --- Recurso ---
    Optional<RecursoRecord> findRecurso(Integer id);
    Optional<RecursoRecord> findRecursoByNome(String nome);
    List<RecursoRecord> findAllRecursos();
    Integer saveRecurso(String nome, String descricao, int ordem, String icone, String url);
    void updateRecurso(Integer id, String nome, String descricao, int ordem, String icone, String url, int expectedVersion);
    void deleteRecurso(Integer id, int expectedVersion);

    // --- Permissão ---
    Optional<PermissaoRecord> findPermissao(String userId, Integer recursoId);
    List<PermissaoRecord> findPermissoesByUser(String userId);
    void savePermissao(String userId, Integer recursoId, boolean inserir, boolean consultar, boolean alterar, boolean excluir);
    void updatePermissao(String userId, Integer recursoId, boolean inserir, boolean consultar, boolean alterar, boolean excluir, int expectedVersion);
    void deletePermissao(String userId, Integer recursoId, int expectedVersion);

    record UserRecord(String id, String cpf, String nome, String email, String imagem,
                      LocalDate dataCadastro, String passwordHash, boolean active,
                      Integer roleId, String roleNome, int version) {}

    record RoleRecord(Integer id, String nome, String descricao, int version) {}

    record RecursoRecord(Integer id, String nome, String descricao, int ordem,
                         String icone, String url, int version) {}

    record PermissaoRecord(String userId, Integer recursoId, String recursoNome,
                           boolean inserir, boolean consultar, boolean alterar,
                           boolean excluir, int version) {}
}
