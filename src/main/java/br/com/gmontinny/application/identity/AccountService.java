package br.com.gmontinny.application.identity;

import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class AccountService {

    private final IdentityStore store;
    private final PasswordEncoder passwords;

    public AccountService(IdentityStore store, PasswordEncoder passwords) {
        this.store = store;
        this.passwords = passwords;
    }

    // --- Usuário ---

    @Auditable(operacao = "CRIAR", recurso = "account")
    public String createAccount(String cpf, String nome, String email, String password, Integer roleId) {
        String id = UUID.randomUUID().toString();
        store.saveUser(id, cpf, nome, email, passwords.encode(password), roleId);
        return id;
    }

    public IdentityStore.UserRecord findAccount(String userId) {
        return store.findUser(userId).orElseThrow(AccountNotFound::new);
    }

    public List<IdentityStore.UserRecord> listAccounts() {
        return store.findAllUsers();
    }

    @Auditable(operacao = "ALTERAR", recurso = "account")
    public void updateAccount(String userId, String nome, String email, String imagem, Integer roleId, int expectedVersion) {
        store.updateUser(userId, nome, email, imagem, roleId, expectedVersion);
    }

    @Auditable(operacao = "ALTERAR_SENHA", recurso = "account")
    public void changePassword(String userId, String newPassword, int expectedVersion) {
        store.updatePassword(userId, passwords.encode(newPassword), expectedVersion);
    }

    @Auditable(operacao = "ALTERAR_STATUS", recurso = "account")
    public void changeStatus(String userId, boolean active, int expectedVersion) {
        store.updateStatus(userId, active, expectedVersion);
    }

    // --- Role ---

    @Cacheable("roles")
    public IdentityStore.RoleRecord findRole(Integer id) {
        return store.findRole(id).orElseThrow(RoleNotFound::new);
    }

    @Cacheable("roles")
    public List<IdentityStore.RoleRecord> listRoles() {
        return store.findAllRoles();
    }

    @CacheEvict(value = "roles", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "role")
    public Integer createRole(String nome, String descricao) {
        return store.saveRole(nome, descricao);
    }

    @CacheEvict(value = "roles", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "role")
    public void updateRole(Integer id, String nome, String descricao, int expectedVersion) {
        store.updateRole(id, nome, descricao, expectedVersion);
    }

    @CacheEvict(value = "roles", allEntries = true)
    @Auditable(operacao = "REMOVER", recurso = "role")
    public void deleteRole(Integer id, int expectedVersion) {
        store.deleteRole(id, expectedVersion);
    }

    // --- Recurso ---

    @Cacheable("recursos")
    public IdentityStore.RecursoRecord findRecurso(Integer id) {
        return store.findRecurso(id).orElseThrow(RecursoNotFound::new);
    }

    @Cacheable("recursos")
    public List<IdentityStore.RecursoRecord> listRecursos() {
        return store.findAllRecursos();
    }

    @CacheEvict(value = "recursos", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "recurso")
    public Integer createRecurso(String nome, String descricao, int ordem, String icone, String url) {
        return store.saveRecurso(nome, descricao, ordem, icone, url);
    }

    @CacheEvict(value = "recursos", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "recurso")
    public void updateRecurso(Integer id, String nome, String descricao, int ordem, String icone, String url, int expectedVersion) {
        store.updateRecurso(id, nome, descricao, ordem, icone, url, expectedVersion);
    }

    @CacheEvict(value = "recursos", allEntries = true)
    @Auditable(operacao = "REMOVER", recurso = "recurso")
    public void deleteRecurso(Integer id, int expectedVersion) {
        store.deleteRecurso(id, expectedVersion);
    }

    // --- Permissão ---

    public IdentityStore.PermissaoRecord findPermissao(String userId, Integer recursoId) {
        return store.findPermissao(userId, recursoId).orElseThrow(PermissaoNotFound::new);
    }

    @Cacheable(value = "permissoes", key = "#userId")
    public List<IdentityStore.PermissaoRecord> listPermissoes(String userId) {
        return store.findPermissoesByUser(userId);
    }

    @CacheEvict(value = "permissoes", key = "#userId")
    @Auditable(operacao = "DEFINIR", recurso = "permissao")
    public void setPermissao(String userId, Integer recursoId,
                             boolean inserir, boolean consultar, boolean alterar, boolean excluir,
                             Integer expectedVersion) {
        if (expectedVersion == null) {
            store.savePermissao(userId, recursoId, inserir, consultar, alterar, excluir);
        } else {
            store.updatePermissao(userId, recursoId, inserir, consultar, alterar, excluir, expectedVersion);
        }
    }

    @CacheEvict(value = "permissoes", key = "#userId")
    @Auditable(operacao = "REMOVER", recurso = "permissao")
    public void removePermissao(String userId, Integer recursoId, int expectedVersion) {
        store.deletePermissao(userId, recursoId, expectedVersion);
    }

    public boolean allowed(String userId, Integer recursoId, Operation op) {
        return store.findPermissao(userId, recursoId).map(p -> switch (op) {
            case CREATE -> p.inserir();
            case READ   -> p.consultar();
            case UPDATE -> p.alterar();
            case DELETE -> p.excluir();
        }).orElse(false);
    }

    public boolean allowedByNome(String userId, String recursoNome, Operation op) {
        return store.findRecursoByNome(recursoNome)
                .map(r -> allowed(userId, r.id(), op))
                .orElse(false);
    }

    public IdentityStore getStore() { return store; }

    public enum Operation { CREATE, READ, UPDATE, DELETE }

    public static class AccountNotFound extends RuntimeException {
        public AccountNotFound() { super("conta não encontrada"); }
    }
    public static class RoleNotFound extends RuntimeException {
        public RoleNotFound() { super("role não encontrada"); }
    }
    public static class RecursoNotFound extends RuntimeException {
        public RecursoNotFound() { super("recurso não encontrado"); }
    }
    public static class PermissaoNotFound extends RuntimeException {
        public PermissaoNotFound() { super("permissão não encontrada"); }
    }
}
