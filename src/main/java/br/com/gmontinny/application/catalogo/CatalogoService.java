package br.com.gmontinny.application.catalogo;

import br.com.gmontinny.domain.catalogo.*;
import br.com.gmontinny.infrastructure.audit.Auditable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CatalogoService {

    private final CatalogoStore store;

    public CatalogoService(CatalogoStore store) { this.store = store; }

    // --- Grupo ---

    @Cacheable("grupos")
    public List<Grupo> listarGrupos() { return store.findAllGrupos(); }

    @CacheEvict(value = "grupos", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "grupo")
    public Long criarGrupo(String descricao) { return store.saveGrupo(new Grupo(descricao)); }

    @CacheEvict(value = "grupos", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "grupo")
    public void alterarGrupo(Long id, String descricao, int version) {
        var g = store.findGrupo(id).orElseThrow(RecursoNaoEncontrado::new);
        g.alterarDescricao(descricao);
        store.updateGrupo(id, g.getDescricao(), version);
    }

    @CacheEvict(value = "grupos", allEntries = true)
    @Auditable(operacao = "REMOVER", recurso = "grupo")
    public void removerGrupo(Long id, int version) { store.deleteGrupo(id, version); }

    // --- Subgrupo ---

    @Cacheable("subgrupos")
    public List<Subgrupo> listarSubgrupos() { return store.findAllSubgrupos(); }

    @CacheEvict(value = "subgrupos", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "subgrupo")
    public Long criarSubgrupo(String descricao) { return store.saveSubgrupo(new Subgrupo(descricao)); }

    @CacheEvict(value = "subgrupos", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "subgrupo")
    public void alterarSubgrupo(Long id, String descricao, int version) {
        var s = store.findSubgrupo(id).orElseThrow(RecursoNaoEncontrado::new);
        s.alterarDescricao(descricao);
        store.updateSubgrupo(id, s.getDescricao(), version);
    }

    @CacheEvict(value = "subgrupos", allEntries = true)
    @Auditable(operacao = "REMOVER", recurso = "subgrupo")
    public void removerSubgrupo(Long id, int version) { store.deleteSubgrupo(id, version); }

    // --- Marca ---

    @Cacheable("marcas")
    public List<Marca> listarMarcas() { return store.findAllMarcas(); }

    @CacheEvict(value = "marcas", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "marca")
    public Long criarMarca(String descricao) { return store.saveMarca(new Marca(descricao)); }

    @CacheEvict(value = "marcas", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "marca")
    public void alterarMarca(Long id, String descricao, int version) {
        var m = store.findMarca(id).orElseThrow(RecursoNaoEncontrado::new);
        m.alterarDescricao(descricao);
        store.updateMarca(id, m.getDescricao(), version);
    }

    @CacheEvict(value = "marcas", allEntries = true)
    @Auditable(operacao = "REMOVER", recurso = "marca")
    public void removerMarca(Long id, int version) { store.deleteMarca(id, version); }

    // --- Secretaria ---

    @Cacheable("secretarias")
    public List<Secretaria> listarSecretarias() { return store.findAllSecretarias(); }

    @CacheEvict(value = "secretarias", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "secretaria")
    public Long criarSecretaria(String descricao) { return criarSecretaria(descricao, null); }

    @CacheEvict(value = "secretarias", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "secretaria")
    public Long criarSecretaria(String descricao, String sigla) {
        return store.saveSecretaria(new Secretaria(descricao, sigla));
    }

    @CacheEvict(value = "secretarias", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "secretaria")
    public void alterarSecretaria(Long id, String descricao, int version) {
        var s = store.findSecretaria(id).orElseThrow(RecursoNaoEncontrado::new);
        s.alterarDescricao(descricao);
        store.updateSecretaria(id, s.getDescricao(), s.getSigla(), version);
    }

    @CacheEvict(value = "secretarias", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "secretaria")
    public void alterarSecretaria(Long id, String descricao, String sigla, int version) {
        var s = store.findSecretaria(id).orElseThrow(RecursoNaoEncontrado::new);
        s.alterar(descricao, sigla);
        store.updateSecretaria(id, s.getDescricao(), s.getSigla(), version);
    }

    @CacheEvict(value = "secretarias", allEntries = true)
    @Auditable(operacao = "REMOVER", recurso = "secretaria")
    public void removerSecretaria(Long id, int version) { store.deleteSecretaria(id, version); }

    // --- Setor ---

    @Cacheable("setores")
    public List<Setor> listarSetores() { return store.findAllSetores(); }

    @CacheEvict(value = "setores", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "setor")
    public Long criarSetor(String descricao) { return store.saveSetor(new Setor(descricao)); }

    @CacheEvict(value = "setores", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "setor")
    public void alterarSetor(Long id, String descricao, int version) {
        var s = store.findSetor(id).orElseThrow(RecursoNaoEncontrado::new);
        s.alterarDescricao(descricao);
        store.updateSetor(id, s.getDescricao(), version);
    }

    @CacheEvict(value = "setores", allEntries = true)
    @Auditable(operacao = "REMOVER", recurso = "setor")
    public void removerSetor(Long id, int version) { store.deleteSetor(id, version); }

    // --- Material ---

    @Cacheable("materiais")
    public List<Material> listarMateriais() { return store.findAllMateriais(); }

    @CacheEvict(value = "materiais", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "material")
    public Long criarMaterial(String descricao, Long subgrupoId) {
        return store.saveMaterial(new Material(descricao, subgrupoId));
    }

    @CacheEvict(value = "materiais", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "material")
    public void alterarMaterial(Long id, String descricao, int version) {
        var m = store.findMaterial(id).orElseThrow(RecursoNaoEncontrado::new);
        m.alterarDescricao(descricao);
        store.updateMaterial(id, m.getDescricao(), version);
    }

    @CacheEvict(value = "materiais", allEntries = true)
    @Auditable(operacao = "REMOVER", recurso = "material")
    public void removerMaterial(Long id, int version) { store.deleteMaterial(id, version); }

    // --- Modelo ---

    @Cacheable("modelos")
    public List<Modelo> listarModelos() { return store.findAllModelos(); }

    @CacheEvict(value = "modelos", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "modelo")
    public Long criarModelo(String descricao, Long marcaId) {
        return store.saveModelo(new Modelo(descricao, marcaId));
    }

    @CacheEvict(value = "modelos", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "modelo")
    public void alterarModelo(Long id, String descricao, int version) {
        var m = store.findModelo(id).orElseThrow(RecursoNaoEncontrado::new);
        m.alterarDescricao(descricao);
        store.updateModelo(id, m.getDescricao(), version);
    }

    @CacheEvict(value = "modelos", allEntries = true)
    @Auditable(operacao = "REMOVER", recurso = "modelo")
    public void removerModelo(Long id, int version) { store.deleteModelo(id, version); }

    // --- Local ---

    @Cacheable("locais")
    public List<Local> listarLocais() { return store.findAllLocais(); }

    @CacheEvict(value = "locais", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "local")
    public Long criarLocal(String descricao, Long setorId) {
        return store.saveLocal(new Local(descricao, setorId));
    }

    @CacheEvict(value = "locais", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "local")
    public void alterarLocal(Long id, String descricao, int version) {
        var l = store.findLocal(id).orElseThrow(RecursoNaoEncontrado::new);
        l.alterarDescricao(descricao);
        store.updateLocal(id, l.getDescricao(), version);
    }

    @CacheEvict(value = "locais", allEntries = true)
    @Auditable(operacao = "GEORREFERENCIAR", recurso = "local")
    public void georreferenciarLocal(Long id, double lat, double lon, int version) {
        store.findLocal(id).orElseThrow(RecursoNaoEncontrado::new);
        var coord = new CoordenadaGeografica(lat, lon);
        store.updateLocalCoordenada(id, coord.latitude(), coord.longitude(), version);
    }

    @CacheEvict(value = "locais", allEntries = true)
    @Auditable(operacao = "REMOVER", recurso = "local")
    public void removerLocal(Long id, int version) { store.deleteLocal(id, version); }

    // --- Fornecedor ---

    @Cacheable("fornecedores")
    public List<Fornecedor> listarFornecedores() { return store.findAllFornecedores(); }

    @CacheEvict(value = "fornecedores", allEntries = true)
    @Auditable(operacao = "CRIAR", recurso = "fornecedor")
    public Long criarFornecedor(String razaoSocial, String nomeFantasia, String cnpj,
                                String email, String telefone, String celular,
                                String contato, String endereco, String bairro) {
        return store.saveFornecedor(new Fornecedor(razaoSocial, nomeFantasia, cnpj,
                email, telefone, celular, contato, endereco, bairro));
    }

    @CacheEvict(value = "fornecedores", allEntries = true)
    @Auditable(operacao = "ALTERAR", recurso = "fornecedor")
    public void alterarFornecedor(Long id, String razaoSocial, String nomeFantasia,
                                  String email, String telefone, String celular,
                                  String contato, String endereco, String bairro, int version) {
        var f = store.findFornecedor(id).orElseThrow(RecursoNaoEncontrado::new);
        f.atualizar(razaoSocial, nomeFantasia, email, telefone, celular, contato, endereco, bairro);
        store.updateFornecedor(id, f, version);
    }

    @CacheEvict(value = "fornecedores", allEntries = true)
    @Auditable(operacao = "REMOVER", recurso = "fornecedor")
    public void removerFornecedor(Long id, int version) { store.deleteFornecedor(id, version); }

    // --- Exceções ---

    public static class RecursoNaoEncontrado extends RuntimeException {
        public RecursoNaoEncontrado() { super("recurso não encontrado"); }
    }
}
