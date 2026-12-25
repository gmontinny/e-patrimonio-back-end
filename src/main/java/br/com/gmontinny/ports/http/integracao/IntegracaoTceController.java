package br.com.gmontinny.ports.http.integracao;

import br.com.gmontinny.application.integracao.IntegracaoTceService;
import br.com.gmontinny.domain.integracao.RemessaTce;
import br.com.gmontinny.infrastructure.integracao.TceExporterRegistry;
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
import jakarta.validation.constraints.Positive;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/integracao/tce")
@Tag(name = "Integração TCE", description = "Prestação de contas plugável para Tribunais de Contas (`MT_APLIC` em XML/ZIP validado por XSD e `NACIONAL_MCASP` em JSON): pré-validação, geração de remessa, download do arquivo e registro de protocolo.")
public class IntegracaoTceController {

    private final IntegracaoTceService service;

    public IntegracaoTceController(IntegracaoTceService service) {
        this.service = service;
    }

    @GetMapping("/layouts")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar layouts TCE disponíveis",
            description = "Retorna todos os adaptadores registrados na aplicação (ex.: `NACIONAL_MCASP / 2025`, `MT_APLIC / 2025`). Requer permissão `integracao_tce:consultar`.")
    @ApiResponse(responseCode = "200", description = "Lista de layouts disponíveis retornada com sucesso.")
    ResponseEntity<CollectionModel<LayoutResponse>> listarLayouts() {
        var items = service.listarLayouts().stream().map(this::toLayoutResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(IntegracaoTceController.class).listarLayouts()).withSelfRel()));
    }

    @PostMapping("/remessas/pre-validar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Pré-validar dados antes de gerar remessa",
            description = "Executa as regras de validação do adaptador TCE escolhido **sem persistir** remessa, retornando críticas `ERRO` (impeditivas) e `AVISO` com links HATEOAS de correção. Requer permissão `integracao_tce:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pré-validação concluída (lista vazia indica ausência de pendências)."),
            @ApiResponse(responseCode = "422", description = "Adaptador TCE inexistente ou parâmetros inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<List<CriticaResponse>> preValidar(@Valid @RequestBody GerarRemessaRequest req) {
        var criticas = service.preValidar(
                req.enteId(), req.unidadeGestoraId(),
                req.tceCodigo(), req.layoutVersao(),
                req.competencia(), RemessaTce.TipoCarga.valueOf(req.tipoCarga()));
        return ResponseEntity.ok(criticas.stream()
                .map(c -> new CriticaResponse(c.getSeveridade().name(), c.getMensagem(),
                        c.getCampo(), c.getLinkCorrecao()))
                .toList());
    }

    @PostMapping("/remessas")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).CREATE)")
    @Operation(summary = "Gerar e persistir remessa TCE",
            description = "Executa pré-validação, gera o pacote (XML/ZIP validado por XSD no `MT_APLIC` ou JSON no `NACIONAL_MCASP`), calcula hash SHA-256 e persiste a remessa com status `GERADA_VALIDADA`. Bloqueia com `422` se houver crítica `ERRO`. Requer permissão `integracao_tce:inserir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Remessa gerada e persistida com sucesso.",
                    headers = @Header(name = "Location", description = "URI da remessa gerada.", schema = @Schema(type = "string", example = "/api/v1/integracao/tce/remessas/1"))),
            @ApiResponse(responseCode = "422", description = "Críticas impeditivas na pré-validação, falha de validação XSD ou parâmetros inválidos.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<RemessaResponse> gerarRemessa(@Valid @RequestBody GerarRemessaRequest req) {
        var remessa = service.gerarRemessa(
                req.enteId(), req.unidadeGestoraId(),
                req.tceCodigo(), req.layoutVersao(),
                req.competencia(), RemessaTce.TipoCarga.valueOf(req.tipoCarga()));
        var uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(remessa.getId()).toUri();
        return ResponseEntity.created(uri).body(toRemessaResponse(remessa));
    }

    @GetMapping("/remessas/{id}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Consultar metadados da remessa",
            description = "Retorna status, hash SHA-256, protocolo e dados da remessa gerada. Requer permissão `integracao_tce:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Remessa encontrada."),
            @ApiResponse(responseCode = "404", description = "Remessa não encontrada.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<RemessaResponse> buscarRemessa(
            @Parameter(description = "ID da remessa.", example = "1") @PathVariable Long id) {
        return ResponseEntity.ok(toRemessaResponse(service.findRemessa(id)));
    }

    @GetMapping("/remessas/{id}/arquivo")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Baixar arquivo da remessa (ZIP ou JSON)",
            description = "Faz download do arquivo binário gerado pela remessa (`application/zip` para `MT_APLIC`, `application/json` para `NACIONAL_MCASP`) com cabeçalho `Content-Disposition: attachment`. Requer permissão `integracao_tce:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Arquivo da remessa retornado para download.",
                    content = {
                            @Content(mediaType = "application/zip", schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "application/json", schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "204", description = "Remessa sem conteúdo binário armazenado."),
            @ApiResponse(responseCode = "404", description = "Remessa não encontrada.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<byte[]> downloadArquivo(
            @Parameter(description = "ID da remessa.", example = "1") @PathVariable Long id) {
        var remessa = service.findRemessa(id);
        byte[] conteudo = remessa.getConteudoArquivo();
        if (conteudo == null || conteudo.length == 0) {
            return ResponseEntity.noContent().build();
        }
        String nomeArquivo = remessa.getNomeArquivo() != null ? remessa.getNomeArquivo() : "remessa_" + id;
        String contentType = remessa.getContentType() != null ? remessa.getContentType() : "application/octet-stream";
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(contentType));
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(nomeArquivo).build());
        return ResponseEntity.ok().headers(headers).body(conteudo);
    }

    @PatchMapping("/remessas/{id}/protocolo")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'integracao_tce',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Registrar protocolo de envio ao TCE",
            description = "Registra o número de protocolo emitido pelo Tribunal de Contas e transiciona a remessa para `ACEITA`. Exige `version`. Requer permissão `integracao_tce:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Protocolo registrado e remessa marcada como `ACEITA`."),
            @ApiResponse(responseCode = "404", description = "Remessa não encontrada.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Transição de estado inválida ou protocolo em branco.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<RemessaResponse> registrarProtocolo(
            @Parameter(description = "ID da remessa.", example = "1") @PathVariable Long id,
            @Valid @RequestBody ProtocoloRequest req) {
        return ResponseEntity.ok(toRemessaResponse(
                service.registrarProtocolo(id, req.protocolo(), req.version())));
    }

    // --- mapeamento ---

    private LayoutResponse toLayoutResponse(TceExporterRegistry.LayoutDisponivel l) {
        var r = new LayoutResponse(l.tceCodigo(), l.layoutVersao());
        r.add(linkTo(methodOn(IntegracaoTceController.class).listarLayouts()).withRel("layouts"));
        return r;
    }

    private RemessaResponse toRemessaResponse(RemessaTce r) {
        var resp = new RemessaResponse(r.getId(), r.getEnteId(), r.getUnidadeGestoraId(),
                r.getTceCodigo(), r.getLayoutVersao(), r.getCompetencia(),
                r.getTipoCarga().name(), r.getStatus().name(),
                r.getGeradoEm(), r.getHashSha256(), r.getProtocolo(), r.getVersion());
        resp.add(linkTo(methodOn(IntegracaoTceController.class).buscarRemessa(r.getId())).withSelfRel());
        resp.add(linkTo(methodOn(IntegracaoTceController.class).listarLayouts()).withRel("layouts"));
        return resp;
    }

    // --- DTOs ---

    @Schema(name = "GerarRemessaRequest", description = "Parâmetros para pré-validação ou geração de remessa TCE.")
    record GerarRemessaRequest(
            @Schema(description = "ID do ente federativo.", example = "1") @NotNull @Positive Long enteId,
            @Schema(description = "ID da Unidade Gestora.", example = "1") @NotNull @Positive Long unidadeGestoraId,
            @Schema(description = "Código do adaptador TCE.", example = "MT_APLIC", allowableValues = {"MT_APLIC", "NACIONAL_MCASP"}) @NotBlank String tceCodigo,
            @Schema(description = "Versão do leiaute.", example = "2025") @NotBlank String layoutVersao,
            @Schema(description = "Competência de referência (`YYYY-MM`).", example = "2025-01") @NotBlank String competencia,
            @Schema(description = "Tipo da carga de prestação de contas.", example = "MENSAL",
                    allowableValues = {"CARGA_INICIAL", "MENSAL", "INVENTARIO_ANUAL", "RETIFICADORA"}) @NotBlank String tipoCarga) {}

    @Schema(name = "ProtocoloRequest", description = "Número de protocolo retornado pelo Tribunal de Contas.")
    record ProtocoloRequest(
            @Schema(description = "Código do protocolo oficial do TCE.", example = "APLIC-2025-00098765") @NotBlank String protocolo,
            @Schema(description = "Versão atual da remessa.", example = "0") @NotNull Integer version) {}

    @Schema(name = "CriticaResponse", description = "Crítica encontrada durante a pré-validação de uma remessa TCE.")
    record CriticaResponse(
            @Schema(description = "Severidade da crítica (`ERRO` bloqueia geração; `AVISO` apenas alerta).", example = "ERRO", allowableValues = {"ERRO", "AVISO"}) String severidade,
            @Schema(description = "Descrição detalhada da inconsistência.", example = "Bem PAT-2025-0001 sem conta contábil PCASP informada") String mensagem,
            @Schema(description = "Campo afetado (quando aplicável).", example = "contaPcasp") String campo,
            @Schema(description = "Link HATEOAS do recurso a corrigir.", example = "/api/v1/patrimonio/bens/PAT-2025-0001") String linkCorrecao) {}

    @Schema(name = "LayoutResponse", description = "Adaptador de leiaute TCE disponível no sistema.")
    static class LayoutResponse extends RepresentationModel<LayoutResponse> {
        @Schema(description = "Código do adaptador TCE.", example = "MT_APLIC") public final String tceCodigo;
        @Schema(description = "Versão do leiaute suportado.", example = "2025") public final String layoutVersao;

        LayoutResponse(String tceCodigo, String layoutVersao) {
            this.tceCodigo = tceCodigo;
            this.layoutVersao = layoutVersao;
        }
    }

    @Schema(name = "RemessaResponse", description = "Representação HATEOAS dos metadados de uma remessa TCE.")
    static class RemessaResponse extends RepresentationModel<RemessaResponse> {
        @Schema(description = "ID da remessa.", example = "1") public final Long id;
        @Schema(description = "ID do ente.", example = "1") public final Long enteId;
        @Schema(description = "ID da Unidade Gestora.", example = "1") public final Long unidadeGestoraId;
        @Schema(description = "Código do adaptador TCE.", example = "MT_APLIC") public final String tceCodigo;
        @Schema(description = "Versão do leiaute.", example = "2025") public final String layoutVersao;
        @Schema(description = "Competência (`YYYY-MM`).", example = "2025-01") public final String competencia;
        @Schema(description = "Tipo da carga.", example = "MENSAL", allowableValues = {"CARGA_INICIAL", "MENSAL", "INVENTARIO_ANUAL", "RETIFICADORA"}) public final String tipoCarga;
        @Schema(description = "Status atual da remessa.", example = "GERADA_VALIDADA", allowableValues = {"PRE_VALIDADA", "GERADA_VALIDADA", "ENVIADA", "ACEITA", "REJEITADA"}) public final String status;
        @Schema(description = "Data/hora de geração da remessa.") public final LocalDateTime geradoEm;
        @Schema(description = "Hash SHA-256 do arquivo gerado.", example = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855") public final String hashSha256;
        @Schema(description = "Número do protocolo TCE (após envio).", example = "APLIC-2025-00098765") public final String protocolo;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        RemessaResponse(Long id, Long enteId, Long unidadeGestoraId,
                        String tceCodigo, String layoutVersao, String competencia,
                        String tipoCarga, String status, LocalDateTime geradoEm,
                        String hashSha256, String protocolo, int version) {
            this.id = id; this.enteId = enteId; this.unidadeGestoraId = unidadeGestoraId;
            this.tceCodigo = tceCodigo; this.layoutVersao = layoutVersao;
            this.competencia = competencia; this.tipoCarga = tipoCarga; this.status = status;
            this.geradoEm = geradoEm; this.hashSha256 = hashSha256;
            this.protocolo = protocolo; this.version = version;
        }
    }
}

