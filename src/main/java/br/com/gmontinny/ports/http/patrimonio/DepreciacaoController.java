package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.patrimonio.DepreciacaoService;
import br.com.gmontinny.domain.patrimonio.LancamentoDepreciacao;
import br.com.gmontinny.domain.patrimonio.ParametroDepreciacao;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/bens/{bemId}/depreciacao")
@Tag(name = "Patrimônio — Depreciação", description = "Parametrização contábil (NBC TSP 07), apuração mensal idempotente por competência (com fechamento exato no valor residual), histórico e simulação.")
public class DepreciacaoController {

    private final DepreciacaoService service;

    public DepreciacaoController(DepreciacaoService service) { this.service = service; }

    @GetMapping("/parametros")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Consultar parâmetros de depreciação",
            description = "Retorna valor de aquisição, valor residual, vida útil, início da depreciação e cota mensal calculada do bem. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Parâmetros retornados com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem ou parâmetros de depreciação não encontrados.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<ParametroResponse> consultarParametros(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId) {
        return ResponseEntity.ok(toParamResponse(service.findParametroDepreciacao(bemId), bemId));
    }

    @PutMapping("/parametros")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Configurar parâmetros de depreciação",
            description = "Cria ou atualiza (upsert) os parâmetros de depreciação linear (quotas constantes) de um bem. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Parâmetros configurados com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Valores inválidos (ex.: residual maior que aquisição, vida útil <= 0 ou competência fora de `YYYY-MM`).", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<ParametroResponse> configurar(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId,
            @Valid @RequestBody ParametroRequest req) {
        var p = service.configurarDepreciacao(bemId, req.valorAquisicao(), req.valorResidual(),
                req.vidaUtilMeses(), YearMonth.parse(req.inicioDepreciacao()));
        return ResponseEntity.ok(toParamResponse(p, bemId));
    }

    @PostMapping("/apurar")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Apurar depreciação de uma competência",
            description = "Calcula e persiste o lançamento mensal de depreciação para a competência (`YYYY-MM`). Idempotente: rejeita apuração duplicada (`409`), bem baixado (`422`) ou bem já totalmente depreciado (`422`). A última parcela ajusta centavos para fechamento exato no valor residual. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Depreciação apurada e registrada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem ou parâmetros não encontrados.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Competência já apurada anteriormente para este bem.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Bem baixado, totalmente depreciado ou competência inválida.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<LancamentoResponse> apurar(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId,
            @Valid @RequestBody ApurarRequest req) {
        var l = service.apurarDepreciacao(bemId, YearMonth.parse(req.competencia()));
        return ResponseEntity.ok(toLancamentoResponse(l, bemId));
    }

    @GetMapping("/historico")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Consultar histórico de depreciação",
            description = "Retorna o extrato imutável de todos os lançamentos mensais já apurados para o bem. Requer permissão `patrimonio:consultar`.")
    @ApiResponse(responseCode = "200", description = "Histórico de lançamentos retornado com sucesso.")
    ResponseEntity<CollectionModel<LancamentoResponse>> historico(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId) {
        var items = service.historicoDepreciacao(bemId).stream()
                .map(l -> toLancamentoResponse(l, bemId)).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(DepreciacaoController.class).historico(bemId)).withSelfRel()));
    }

    @GetMapping("/simulacao")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Simular curva completa de depreciação",
            description = "Projeta todas as parcelas da vida útil do bem até atingir o valor residual, **sem persistir** lançamentos no banco. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Projeção calculada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Parâmetros de depreciação não configurados para o bem.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<CollectionModel<LancamentoResponse>> simular(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String bemId) {
        var items = service.simularDepreciacao(bemId).stream()
                .map(l -> toLancamentoResponse(l, bemId)).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(DepreciacaoController.class).simular(bemId)).withSelfRel()));
    }

    private ParametroResponse toParamResponse(ParametroDepreciacao p, String bemId) {
        var r = new ParametroResponse(p.getBemId(), p.getValorAquisicao(), p.getValorResidual(),
                p.getVidaUtilMeses(), p.getInicioDepreciacao().toString(),
                p.taxaMensal(), p.getVersion());
        r.add(linkTo(methodOn(DepreciacaoController.class).consultarParametros(bemId)).withSelfRel());
        r.add(linkTo(methodOn(DepreciacaoController.class).historico(bemId)).withRel("historico"));
        r.add(linkTo(methodOn(DepreciacaoController.class).simular(bemId)).withRel("simulacao"));
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(bemId)).withRel("bem"));
        return r;
    }

    private LancamentoResponse toLancamentoResponse(LancamentoDepreciacao l, String bemId) {
        var r = new LancamentoResponse(l.getId(), l.getBemId(), l.getCompetencia().toString(),
                l.getValorDepreciadoPeriodo(), l.getDepreciacaoAcumulada(),
                l.getValorContabilLiquido(), l.getVersion());
        r.add(linkTo(methodOn(DepreciacaoController.class).historico(bemId)).withRel("historico"));
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(bemId)).withRel("bem"));
        return r;
    }

    @Schema(name = "ParametroDepreciacaoRequest", description = "Parâmetros para cálculo de depreciação linear (quotas constantes).")
    record ParametroRequest(
            @Schema(description = "Valor bruto de aquisição/incorporação do bem.", example = "12000.00")
            @NotNull @Positive BigDecimal valorAquisicao,
            @Schema(description = "Valor residual mínimo (o valor contábil líquido nunca cai abaixo deste valor).", example = "2000.00")
            @NotNull BigDecimal valorResidual,
            @Schema(description = "Vida útil estimada em meses (ex.: 60 = 5 anos).", example = "60")
            @NotNull @Positive Integer vidaUtilMeses,
            @Schema(description = "Competência inicial de depreciação no formato `YYYY-MM`.", example = "2025-01")
            @NotNull String inicioDepreciacao) {}

    @Schema(name = "ApurarDepreciacaoRequest", description = "Competência mensal a ser apurada.")
    record ApurarRequest(
            @Schema(description = "Competência no formato `YYYY-MM`.", example = "2025-02")
            @NotNull String competencia) {}

    @Schema(name = "ParametroDepreciacaoResponse", description = "Representação HATEOAS dos parâmetros de depreciação.")
    static class ParametroResponse extends RepresentationModel<ParametroResponse> {
        @Schema(description = "Número de tombamento do bem.", example = "PAT-2025-0001") public final String bemId;
        @Schema(description = "Competência de início (`YYYY-MM`).", example = "2025-01") public final String inicioDepreciacao;
        @Schema(description = "Valor de aquisição.", example = "12000.00") public final BigDecimal valorAquisicao;
        @Schema(description = "Valor residual.", example = "2000.00") public final BigDecimal valorResidual;
        @Schema(description = "Cota mensal calculada de depreciação.", example = "166.67") public final BigDecimal taxaMensal;
        @Schema(description = "Vida útil em meses.", example = "60") public final int vidaUtilMeses;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        ParametroResponse(String bemId, BigDecimal valorAquisicao, BigDecimal valorResidual,
                          int vidaUtilMeses, String inicioDepreciacao, BigDecimal taxaMensal, int version) {
            this.bemId = bemId; this.valorAquisicao = valorAquisicao;
            this.valorResidual = valorResidual; this.vidaUtilMeses = vidaUtilMeses;
            this.inicioDepreciacao = inicioDepreciacao; this.taxaMensal = taxaMensal;
            this.version = version;
        }
    }

    @Schema(name = "LancamentoDepreciacaoResponse", description = "Representação HATEOAS de um lançamento mensal de depreciação.")
    static class LancamentoResponse extends RepresentationModel<LancamentoResponse> {
        @Schema(description = "ID do lançamento (nulo em simulações).", example = "1") public final Long id;
        @Schema(description = "Número de tombamento do bem.", example = "PAT-2025-0001") public final String bemId;
        @Schema(description = "Competência (`YYYY-MM`).", example = "2025-02") public final String competencia;
        @Schema(description = "Valor depreciado no mês.", example = "166.67") public final BigDecimal valorDepreciadoPeriodo;
        @Schema(description = "Depreciação acumulada até esta competência.", example = "333.34") public final BigDecimal depreciacaoAcumulada;
        @Schema(description = "Valor contábil líquido após o lançamento.", example = "11666.66") public final BigDecimal valorContabilLiquido;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        LancamentoResponse(Long id, String bemId, String competencia,
                           BigDecimal valorDepreciadoPeriodo, BigDecimal depreciacaoAcumulada,
                           BigDecimal valorContabilLiquido, int version) {
            this.id = id; this.bemId = bemId; this.competencia = competencia;
            this.valorDepreciadoPeriodo = valorDepreciadoPeriodo;
            this.depreciacaoAcumulada = depreciacaoAcumulada;
            this.valorContabilLiquido = valorContabilLiquido; this.version = version;
        }
    }
}

