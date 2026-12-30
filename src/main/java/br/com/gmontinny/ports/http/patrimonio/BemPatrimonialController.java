package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.domain.catalogo.CoordenadaGeografica;
import br.com.gmontinny.domain.patrimonio.BemPatrimonial;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/bens")
@Tag(name = "Patrimônio — Bens", description = "Cadastro, consulta e manutenção de bens patrimoniais tombados. Bens baixados não podem ser alterados nem excluídos fisicamente.")
public class BemPatrimonialController {

    private final PatrimonioService service;

    public BemPatrimonialController(PatrimonioService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar bens patrimoniais", description = "Retorna todos os bens cadastrados com links HATEOAS. Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de bens retornada com sucesso.")
    ResponseEntity<CollectionModel<BemResponse>> listar() {
        var items = service.listarBens().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(BemPatrimonialController.class).listar()).withSelfRel()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Buscar bem por tombamento", description = "Consulta um bem patrimonial pelo seu número de tombamento (plaqueta). Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Bem encontrado."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<BemResponse> buscar(
            @Parameter(description = "Número de tombamento (plaqueta) do bem.", example = "PAT-2025-0001") @PathVariable String id) {
        return ResponseEntity.ok(toResponse(service.findBem(id)));
    }

    @PostMapping
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Cadastrar bem patrimonial",
            description = "Incorpora um novo bem patrimonial vinculando material, modelo, fornecedor e local físico. Operação auditada no MongoDB. Requer permissão `patrimonio:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Bem cadastrado com sucesso.",
                    headers = @Header(name = "Location", description = "URI do bem cadastrado.", schema = @Schema(type = "string", example = "/api/v1/patrimonio/bens/PAT-2025-0001"))),
            @ApiResponse(responseCode = "409", description = "Número de tombamento ou número de série já cadastrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Dados inválidos (campos obrigatórios, situação inválida ou IDs inexistentes).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> cadastrar(@Valid @RequestBody CadastrarRequest req) {
        service.cadastrarBem(req.id(), req.serial(),
                BemPatrimonial.Situacao.valueOf(req.situacao()),
                req.observacao(), req.imagem(),
                req.materialId(), req.modeloId(), req.fornecedorId(), req.localId());
        var uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(req.id()).toUri();
        return ResponseEntity.created(uri).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Alterar bem patrimonial",
            description = "Atualiza situação, número de série, observação e imagem de um bem ativo. Bens já baixados não podem ser alterados (`422`). Exige `version`. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Bem atualizado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Bem já baixado ou dados inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> alterar(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id,
            @Valid @RequestBody AlterarRequest req) {
        service.alterarBem(id, BemPatrimonial.Situacao.valueOf(req.situacao()),
                req.serial(), req.observacao(), req.imagem(), req.version());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover bem patrimonial",
            description = "Remove um bem ainda não baixado/tombado definitivamente. **Atenção:** bens com baixa registrada têm exclusão física bloqueada (`422`) por conformidade pública; use o fluxo formal de baixa. Requer permissão `patrimonio:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Bem removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Exclusão física bloqueada (bem já possui baixa formal).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> remover(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id,
            @Parameter(description = "Versão atual do registro.", example = "0") @RequestParam int version) {
        service.removerBem(id, version);
        return ResponseEntity.noContent().build();
    }

    private BemResponse toResponse(BemPatrimonial b) {
        return toResponseStatic(b);
    }

    static BemResponse toResponseStatic(BemPatrimonial b) {
        CoordenadaGeografica c = b.getCoordenada();
        var r = new BemResponse(b.getId(), b.getSerial(), b.getSituacao().name(),
                b.isStatusBaixa(), b.getObservacao(), b.getImagem(),
                b.getMaterialId(), b.getModeloId(), b.getFornecedorId(), b.getLocalId(),
                c != null ? c.latitude() : null,
                c != null ? c.longitude() : null,
                b.getVersion());
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(b.getId())).withSelfRel());
        r.add(linkTo(methodOn(BemPatrimonialController.class).listar()).withRel("bens"));
        if (b.getImagem() != null && !b.getImagem().isBlank()) {
            r.add(linkTo(methodOn(BemMidiaController.class).obterFoto(b.getId())).withRel("imagem"));
        }
        r.add(linkTo(methodOn(BemMidiaController.class).listarAnexos(b.getId())).withRel("anexos"));
        r.add(linkTo(methodOn(BemMidiaController.class).dossiePdf(b.getId(), false, null)).withRel("dossie-pdf"));
        return r;
    }

    @Schema(name = "BemCadastrarRequest", description = "Dados para incorporação de novo bem patrimonial.")
    record CadastrarRequest(
            @Schema(description = "Número único de tombamento (plaqueta).", example = "PAT-2025-0001")
            @NotBlank @Size(max = 50) String id,
            @Schema(description = "Número de série do fabricante (opcional).", example = "SN-DELL-998877")
            @Size(max = 100) String serial,
            @Schema(description = "Situação operacional do bem.", example = "ATIVO", allowableValues = {"ATIVO", "INATIVO"})
            @NotBlank @Pattern(regexp = "ATIVO|INATIVO") String situacao,
            @Schema(description = "Observações adicionais sobre o bem.", example = "Adquirido via Pregão Eletrônico 012/2025")
            @Size(max = 500) String observacao,
            @Schema(description = "URL ou caminho da foto do bem.", example = "/uploads/bens/pat-2025-0001.jpg")
            @Size(max = 255) String imagem,
            @Schema(description = "ID do material no catálogo.", example = "1")
            @NotNull @Positive Long materialId,
            @Schema(description = "ID do modelo no catálogo.", example = "1")
            @NotNull @Positive Long modeloId,
            @Schema(description = "ID do fornecedor no catálogo.", example = "1")
            @NotNull @Positive Long fornecedorId,
            @Schema(description = "ID do local físico de alocação inicial.", example = "1")
            @NotNull @Positive Long localId) {}

    @Schema(name = "BemAlterarRequest", description = "Dados para atualização de um bem patrimonial ativo.")
    record AlterarRequest(
            @Schema(description = "Situação operacional do bem.", example = "ATIVO", allowableValues = {"ATIVO", "INATIVO"})
            @NotBlank @Pattern(regexp = "ATIVO|INATIVO") String situacao,
            @Schema(description = "Número de série do fabricante.", example = "SN-DELL-998877")
            @Size(max = 100) String serial,
            @Schema(description = "Observações adicionais.", example = "Manutenção preventiva realizada em 05/2025")
            @Size(max = 500) String observacao,
            @Schema(description = "URL ou caminho da foto.", example = "/uploads/bens/pat-2025-0001.jpg")
            @Size(max = 255) String imagem,
            @Schema(description = "Versão atual do registro (concorrência otimista).", example = "0")
            @NotNull Integer version) {}

    @Schema(name = "BemResponse", description = "Representação HATEOAS de um bem patrimonial.")
    static class BemResponse extends RepresentationModel<BemResponse> {
        @Schema(description = "Número de tombamento.", example = "PAT-2025-0001") public final String id;
        @Schema(description = "Número de série.", example = "SN-DELL-998877") public final String serial;
        @Schema(description = "Situação operacional.", example = "ATIVO", allowableValues = {"ATIVO", "INATIVO"}) public final String situacao;
        @Schema(description = "Observações.") public final String observacao;
        @Schema(description = "URL/caminho da imagem.") public final String imagem;
        @Schema(description = "Indica se o bem possui baixa formal registrada.", example = "false") public final boolean statusBaixa;
        @Schema(description = "ID do material.", example = "1") public final Long materialId;
        @Schema(description = "ID do modelo.", example = "1") public final Long modeloId;
        @Schema(description = "ID do fornecedor.", example = "1") public final Long fornecedorId;
        @Schema(description = "ID do local físico atual.", example = "1") public final Long localId;
        @Schema(description = "Latitude atual (WGS 84).", example = "-15.601411") public final Double latitude;
        @Schema(description = "Longitude atual (WGS 84).", example = "-56.097892") public final Double longitude;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        BemResponse(String id, String serial, String situacao, boolean statusBaixa,
                    String observacao, String imagem,
                    Long materialId, Long modeloId, Long fornecedorId, Long localId,
                    Double latitude, Double longitude, int version) {
            this.id = id; this.serial = serial; this.situacao = situacao;
            this.statusBaixa = statusBaixa; this.observacao = observacao; this.imagem = imagem;
            this.materialId = materialId; this.modeloId = modeloId;
            this.fornecedorId = fornecedorId; this.localId = localId;
            this.latitude = latitude; this.longitude = longitude; this.version = version;
        }
    }
}

