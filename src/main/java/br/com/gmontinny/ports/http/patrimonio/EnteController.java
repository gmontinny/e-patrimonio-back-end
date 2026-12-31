package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.EnteImportacaoService;
import br.com.gmontinny.application.patrimonio.EnteService;
import br.com.gmontinny.domain.patrimonio.Ente;
import br.com.gmontinny.domain.patrimonio.UnidadeGestora;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/entes")
@Tag(name = "Patrimônio — Entes e Unidades Gestoras", description = "Hierarquia pública Multi-Ente / Multi-UF (`Ente` → `Unidade Gestora`) para conformidade MCASP/PCASP, edição com controle de concorrência e importação oficial SICONFI + IBGE.")
public class EnteController {

    private final EnteService service;
    private final EnteImportacaoService importacaoService;

    public EnteController(EnteService service, EnteImportacaoService importacaoService) {
        this.service = service;
        this.importacaoService = importacaoService;
    }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar entes públicos", description = "Lista todos os entes federativos cadastrados. Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de entes retornada com sucesso.")
    ResponseEntity<CollectionModel<EnteResponse>> listar() {
        var items = service.listarEntes().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(EnteController.class).listar()).withSelfRel()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Buscar ente por ID", description = "Retorna os detalhes de um ente federativo pelo ID. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ente encontrado."),
            @ApiResponse(responseCode = "404", description = "Ente não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<EnteResponse> buscar(
            @Parameter(description = "ID do ente.", example = "1") @PathVariable Long id) {
        return ResponseEntity.ok(toResponse(service.findEnte(id)));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Cadastrar ente público", description = "Cadastra um município, estado ou órgão federal com código IBGE, UF, esfera e CNPJ. Requer permissão `patrimonio:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Ente criado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do ente criado.", schema = @Schema(type = "string", example = "/api/v1/patrimonio/entes/1"))),
            @ApiResponse(responseCode = "422", description = "Dados inválidos (UF diferente de 2 caracteres, esfera inválida, etc.).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<EnteResponse> criar(@Valid @RequestBody EnteRequest req) {
        var ente = service.criarEnte(req.nome(), req.uf(), req.codigoIbge(),
                Ente.Esfera.valueOf(req.esfera()), req.cnpj());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(ente.getId()).toUri();
        return ResponseEntity.created(uri).body(toResponse(ente));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Atualizar ente público", description = "Atualiza nome, UF, código IBGE, esfera e CNPJ de um ente público existente. Exige `version` para optimistic locking. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ente atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Ente não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão (`@Version`).", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<EnteResponse> atualizar(
            @Parameter(description = "ID do ente.", example = "1") @PathVariable Long id,
            @Valid @RequestBody EnteAlterarRequest req) {
        var ente = service.alterarEnte(id, req.nome(), req.uf(), req.codigoIbge(),
                Ente.Esfera.valueOf(req.esfera()), req.cnpj(), req.version());
        return ResponseEntity.ok(toResponse(ente));
    }

    @PostMapping("/importar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Importar entes oficiais (SICONFI + IBGE)",
            description = "Consulta as APIs oficiais do Tesouro Nacional (SICONFI) e do IBGE e importa de forma idempotente (sem sobrescrever registros já cadastrados) os entes da UF informada (ex.: `MT`) ou de todo o Brasil (`ALL`). Requer permissão `patrimonio:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Importação concluída com resumo quantitativo."),
            @ApiResponse(responseCode = "422", description = "Parâmetro `uf` inválido.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<ImportacaoEntesResponse> importar(
            @Parameter(description = "Sigla da UF (2 letras, padrão `MT`) ou `ALL` para importar todos os entes brasileiros.", example = "MT")
            @RequestParam(defaultValue = "MT") String uf) {
        var resumo = importacaoService.importarPorUf(uf);
        var resp = new ImportacaoEntesResponse(resumo.uf(), resumo.importados(),
                resumo.ignoradosJaExistentes(), resumo.totalConsultados());
        resp.add(linkTo(methodOn(EnteController.class).listar()).withRel("entes"));
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/{enteId}/unidades-gestoras")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar unidades gestoras do ente", description = "Lista todas as unidades gestoras (UGs) vinculadas a um ente. Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de unidades gestoras retornada com sucesso.")
    ResponseEntity<CollectionModel<UgResponse>> listarUgs(
            @Parameter(description = "ID do ente.", example = "1") @PathVariable Long enteId) {
        var items = service.listarUnidadesGestoras(enteId).stream().map(this::toUgResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(EnteController.class).listarUgs(enteId)).withSelfRel()));
    }

    @PostMapping("/{enteId}/unidades-gestoras")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Cadastrar unidade gestora", description = "Cadastra uma nova Unidade Gestora (UG) vinculada ao ente informado (código único por ente). Requer permissão `patrimonio:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Unidade gestora criada com sucesso.",
                    headers = @Header(name = "Location", description = "URI da unidade gestora criada.", schema = @Schema(type = "string", example = "/api/v1/patrimonio/unidades-gestoras/1"))),
            @ApiResponse(responseCode = "404", description = "Ente não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<UgResponse> criarUg(
            @Parameter(description = "ID do ente.", example = "1") @PathVariable Long enteId,
            @Valid @RequestBody UgRequest req) {
        var ug = service.criarUnidadeGestora(enteId, req.codigo(), req.nome());
        var uri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/patrimonio/unidades-gestoras/{id}").buildAndExpand(ug.getId()).toUri();
        return ResponseEntity.created(uri).body(toUgResponse(ug));
    }

    @PutMapping("/{enteId}/unidades-gestoras/{ugId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Atualizar unidade gestora", description = "Atualiza código e nome de uma Unidade Gestora vinculada ao ente informado. Exige `version` para optimistic locking. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Unidade gestora atualizada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Ente ou unidade gestora não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão (`@Version`).", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<UgResponse> atualizarUg(
            @Parameter(description = "ID do ente.", example = "1") @PathVariable Long enteId,
            @Parameter(description = "ID da unidade gestora.", example = "1") @PathVariable Long ugId,
            @Valid @RequestBody UgAlterarRequest req) {
        var ug = service.alterarUnidadeGestora(enteId, ugId, req.codigo(), req.nome(), req.version());
        return ResponseEntity.ok(toUgResponse(ug));
    }

    private EnteResponse toResponse(Ente e) {
        var r = new EnteResponse(e.getId(), e.getNome(), e.getUf(), e.getCodigoIbge(),
                e.getEsfera().name(), e.getCnpj(), e.getVersion());
        r.add(linkTo(methodOn(EnteController.class).buscar(e.getId())).withSelfRel());
        r.add(linkTo(methodOn(EnteController.class).listarUgs(e.getId())).withRel("unidades-gestoras"));
        return r;
    }

    private UgResponse toUgResponse(UnidadeGestora ug) {
        var r = new UgResponse(ug.getId(), ug.getEnteId(), ug.getCodigo(), ug.getNome(), ug.getVersion());
        r.add(linkTo(methodOn(EnteController.class).buscar(ug.getEnteId())).withRel("ente"));
        r.add(linkTo(methodOn(br.com.gmontinny.ports.http.catalogo.SecretariaController.class).listar(ug.getId())).withRel("secretarias"));
        return r;
    }

    @Schema(name = "EnteRequest", description = "Dados para cadastro de ente federativo.")
    record EnteRequest(
            @Schema(description = "Nome oficial do ente público.", example = "Prefeitura Municipal de Cuiabá") @NotBlank @Size(max = 150) String nome,
            @Schema(description = "Sigla da Unidade Federativa (2 letras).", example = "MT") @NotBlank @Size(min = 2, max = 2) String uf,
            @Schema(description = "Código oficial do IBGE.", example = "5103403") @NotBlank @Size(max = 10) String codigoIbge,
            @Schema(description = "Esfera governamental.", example = "MUNICIPAL", allowableValues = {"FEDERAL", "ESTADUAL", "MUNICIPAL"}) @NotBlank String esfera,
            @Schema(description = "CNPJ do ente.", example = "03.533.064/0001-46") @NotBlank @Size(max = 18) String cnpj) {}

    @Schema(name = "EnteAlterarRequest", description = "Dados para atualização de ente federativo com controle de concorrência.")
    record EnteAlterarRequest(
            @Schema(description = "Nome oficial do ente público.", example = "Prefeitura Municipal de Cuiabá") @NotBlank @Size(max = 150) String nome,
            @Schema(description = "Sigla da Unidade Federativa (2 letras).", example = "MT") @NotBlank @Size(min = 2, max = 2) String uf,
            @Schema(description = "Código oficial do IBGE.", example = "5103403") @NotBlank @Size(max = 10) String codigoIbge,
            @Schema(description = "Esfera governamental.", example = "MUNICIPAL", allowableValues = {"FEDERAL", "ESTADUAL", "MUNICIPAL"}) @NotBlank String esfera,
            @Schema(description = "CNPJ do ente.", example = "03.533.064/0001-46") @NotBlank @Size(max = 18) String cnpj,
            @Schema(description = "Versão atual do registro (`@Version`).", example = "0") @NotNull Integer version) {}

    @Schema(name = "UgRequest", description = "Dados para cadastro de Unidade Gestora.")
    record UgRequest(
            @Schema(description = "Código identificador da UG dentro do ente.", example = "UG-0101") @NotBlank @Size(max = 20) String codigo,
            @Schema(description = "Nome da Unidade Gestora.", example = "Secretaria Municipal de Fazenda") @NotBlank @Size(max = 150) String nome) {}

    @Schema(name = "UgAlterarRequest", description = "Dados para atualização de Unidade Gestora com controle de concorrência.")
    record UgAlterarRequest(
            @Schema(description = "Código identificador da UG dentro do ente.", example = "UG-0101") @NotBlank @Size(max = 20) String codigo,
            @Schema(description = "Nome da Unidade Gestora.", example = "Secretaria Municipal de Fazenda e Planejamento") @NotBlank @Size(max = 150) String nome,
            @Schema(description = "Versão atual do registro (`@Version`).", example = "0") @NotNull Integer version) {}

    @Schema(name = "ImportacaoEntesResponse", description = "Resumo quantitativo da importação oficial SICONFI + IBGE.")
    static class ImportacaoEntesResponse extends RepresentationModel<ImportacaoEntesResponse> {
        @Schema(description = "UF consultada (`MT`, `SP`, ..., ou `ALL`).", example = "MT") public final String uf;
        @Schema(description = "Quantidade de novos entes inseridos.", example = "142") public final int importados;
        @Schema(description = "Quantidade de entes já existentes ignorados (idempotência).", example = "1") public final int ignoradosJaExistentes;
        @Schema(description = "Total de entes retornados pela API oficial.", example = "143") public final int totalConsultados;

        ImportacaoEntesResponse(String uf, int importados, int ignoradosJaExistentes, int totalConsultados) {
            this.uf = uf;
            this.importados = importados;
            this.ignoradosJaExistentes = ignoradosJaExistentes;
            this.totalConsultados = totalConsultados;
        }
    }

    @Schema(name = "EnteResponse", description = "Representação HATEOAS de um ente público.")
    static class EnteResponse extends RepresentationModel<EnteResponse> {
        @Schema(description = "ID do ente.", example = "1") public final Long id;
        @Schema(description = "Nome oficial.", example = "Prefeitura Municipal de Cuiabá") public final String nome;
        @Schema(description = "Sigla da UF.", example = "MT") public final String uf;
        @Schema(description = "Código IBGE.", example = "5103403") public final String codigoIbge;
        @Schema(description = "Esfera governamental.", example = "MUNICIPAL", allowableValues = {"FEDERAL", "ESTADUAL", "MUNICIPAL"}) public final String esfera;
        @Schema(description = "CNPJ.", example = "03.533.064/0001-46") public final String cnpj;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        EnteResponse(Long id, String nome, String uf, String codigoIbge,
                     String esfera, String cnpj, int version) {
            this.id = id; this.nome = nome; this.uf = uf;
            this.codigoIbge = codigoIbge; this.esfera = esfera;
            this.cnpj = cnpj; this.version = version;
        }
    }

    @Schema(name = "UgResponse", description = "Representação HATEOAS de uma Unidade Gestora.")
    static class UgResponse extends RepresentationModel<UgResponse> {
        @Schema(description = "ID da unidade gestora.", example = "1") public final Long id;
        @Schema(description = "ID do ente vinculado.", example = "1") public final Long enteId;
        @Schema(description = "Código da UG.", example = "UG-0101") public final String codigo;
        @Schema(description = "Nome da UG.", example = "Secretaria Municipal de Fazenda") public final String nome;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        UgResponse(Long id, Long enteId, String codigo, String nome, int version) {
            this.id = id; this.enteId = enteId;
            this.codigo = codigo; this.nome = nome; this.version = version;
        }
    }
}

