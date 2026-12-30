package br.com.gmontinny.ports.http.relatorio;

import br.com.gmontinny.application.relatorio.FormatoRelatorio;
import br.com.gmontinny.application.relatorio.RelatorioGerado;
import br.com.gmontinny.application.relatorio.RelatorioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/relatorios")
@Tag(name = "Relatórios Oficiais",
        description = "Emissão de relatórios oficiais em PDF e XLSX (JasperReports 7.x com identidade visual do Governo de Mato Grosso, sem SQL nos templates — preenchidos via coleções JavaBeans). Toda emissão é auditada no MongoDB.")
public class RelatorioController {

    private static final String MEDIA_PDF = "application/pdf";
    private static final String MEDIA_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final RelatorioService service;

    public RelatorioController(RelatorioService service) {
        this.service = service;
    }

    @GetMapping(value = "/patrimonio/{tipo}", produces = {MEDIA_PDF, MEDIA_XLSX})
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'relatorios',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Relatório de Bens Patrimoniais (Analítico, Sintético ou Simplificado)",
            description = "Emite o relatório oficial do acervo patrimonial nos modos `analitico` (A4 Paisagem completo), `sintetico` (consolidado por Secretaria/Setor) ou `simplificado` (listagem rápida de campo). Requer permissão `relatorios:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Relatório gerado com sucesso (PDF ou XLSX).",
                    headers = {
                            @Header(name = "Content-Disposition", description = "inline ou attachment conforme parâmetro download.", schema = @Schema(type = "string")),
                            @Header(name = "X-Report-Verification-Code", description = "Código de autenticidade SHA-256 (12 chars) impresso no rodapé do documento.", schema = @Schema(type = "string"))
                    },
                    content = {
                            @Content(mediaType = MEDIA_PDF, schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = MEDIA_XLSX, schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "422", description = "Tipo ou formato inválido.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<byte[]> patrimonio(
            @Parameter(description = "Tipo do relatório patrimonial.", example = "analitico",
                    schema = @Schema(allowableValues = {"analitico", "sintetico", "simplificado"}))
            @PathVariable String tipo,
            @Parameter(description = "Filtrar por ID da Unidade Gestora.") @RequestParam(required = false) Long unidadeGestoraId,
            @Parameter(description = "Filtrar por ID da Secretaria.") @RequestParam(required = false) Long secretariaId,
            @Parameter(description = "Filtrar por ID do Setor.") @RequestParam(required = false) Long setorId,
            @Parameter(description = "Filtrar por ID do Local físico.") @RequestParam(required = false) Long localId,
            @Parameter(description = "Filtrar por situação do bem (EX: ATIVO, EM_MANUTENCAO, OCIOSO, BAIXADO).") @RequestParam(required = false) String situacao,
            @Parameter(description = "Filtrar por conta contábil PCASP (ex: 1.2.3.1.1.01.02).") @RequestParam(required = false) String contaPcasp,
            @Parameter(description = "Formato de saída.", example = "PDF", schema = @Schema(allowableValues = {"PDF", "XLSX"}, defaultValue = "PDF"))
            @RequestParam(defaultValue = "PDF") String formato,
            @Parameter(description = "Se true, envia Content-Disposition: attachment para download direto.", example = "false")
            @RequestParam(defaultValue = "false") boolean download,
            Authentication auth) {
        var rel = service.gerarPatrimonio(tipo, unidadeGestoraId, secretariaId, setorId, localId,
                situacao, contaPcasp, FormatoRelatorio.fromString(formato), resolveUsuarioId(auth));
        return toResponse(rel, download);
    }

    @GetMapping(value = "/transferencias/{tipo}", produces = {MEDIA_PDF, MEDIA_XLSX})
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'relatorios',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Relatório de Transferências Patrimoniais (Analítico ou Sintético)",
            description = "Emite o histórico analítico de movimentações entre locais físicos ou a consolidação sintética por destino e situação (EM_TRANSITO, RECEBIDA, RECUSADA). Requer permissão `relatorios:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Relatório gerado com sucesso.",
                    content = {
                            @Content(mediaType = MEDIA_PDF, schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = MEDIA_XLSX, schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "422", description = "Tipo ou formato inválido.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<byte[]> transferencias(
            @Parameter(description = "Tipo do relatório.", example = "analitico",
                    schema = @Schema(allowableValues = {"analitico", "sintetico"}))
            @PathVariable String tipo,
            @Parameter(description = "Data inicial (YYYY-MM-DD).", example = "2026-01-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @Parameter(description = "Data final (YYYY-MM-DD).", example = "2026-12-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
            @Parameter(description = "Filtrar por número de tombamento do bem.") @RequestParam(required = false) String bemId,
            @Parameter(description = "Filtrar por ID do local (origem ou destino).") @RequestParam(required = false) Long localId,
            @Parameter(description = "Formato de saída.", example = "PDF", schema = @Schema(allowableValues = {"PDF", "XLSX"}, defaultValue = "PDF"))
            @RequestParam(defaultValue = "PDF") String formato,
            @Parameter(description = "Download como anexo.", example = "false")
            @RequestParam(defaultValue = "false") boolean download,
            Authentication auth) {
        var rel = service.gerarTransferencias(tipo, dataInicio, dataFim, bemId, localId,
                FormatoRelatorio.fromString(formato), resolveUsuarioId(auth));
        return toResponse(rel, download);
    }

    @GetMapping(value = "/transferencias/{transferenciaId}/termo", produces = {MEDIA_PDF, MEDIA_XLSX})
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'relatorios',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Termo Formal de Transferência Patrimonial",
            description = "Gera a guia oficial de transferência de bem com dados de origem, destino, coordenadas, motivo e campos de assinatura. Requer permissão `relatorios:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Termo gerado com sucesso.",
                    content = {
                            @Content(mediaType = MEDIA_PDF, schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = MEDIA_XLSX, schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "404", description = "Transferência não encontrada.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<byte[]> termoTransferencia(
            @Parameter(description = "ID da transferência.", example = "1") @PathVariable Long transferenciaId,
            @Parameter(description = "Formato de saída.", example = "PDF", schema = @Schema(allowableValues = {"PDF", "XLSX"}, defaultValue = "PDF"))
            @RequestParam(defaultValue = "PDF") String formato,
            @Parameter(description = "Download como anexo.", example = "false")
            @RequestParam(defaultValue = "false") boolean download,
            Authentication auth) {
        var rel = service.gerarTermoTransferencia(transferenciaId,
                FormatoRelatorio.fromString(formato), resolveUsuarioId(auth));
        return toResponse(rel, download);
    }

    @GetMapping(value = "/baixas/{tipo}", produces = {MEDIA_PDF, MEDIA_XLSX})
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'relatorios',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Relatório de Baixas Patrimoniais (Analítico ou Sintético)",
            description = "Emite a relação analítica de bens baixados (com processo administrativo, laudo/ata e valor contábil) ou consolidação sintética por modalidade legal. Requer permissão `relatorios:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Relatório gerado com sucesso.",
                    content = {
                            @Content(mediaType = MEDIA_PDF, schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = MEDIA_XLSX, schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "422", description = "Tipo ou formato inválido.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<byte[]> baixas(
            @Parameter(description = "Tipo do relatório.", example = "analitico",
                    schema = @Schema(allowableValues = {"analitico", "sintetico"}))
            @PathVariable String tipo,
            @Parameter(description = "Data inicial (YYYY-MM-DD).")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @Parameter(description = "Data final (YYYY-MM-DD).")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
            @Parameter(description = "Filtrar por modalidade (ALIENACAO_LEILAO, DOACAO, PERMUTA, INUTILIZACAO, EXTRAVIO_FURTO, SINISTRO, TRANSFERENCIA_EXTERNA).")
            @RequestParam(required = false) String modalidade,
            @Parameter(description = "Formato de saída.", example = "PDF", schema = @Schema(allowableValues = {"PDF", "XLSX"}, defaultValue = "PDF"))
            @RequestParam(defaultValue = "PDF") String formato,
            @Parameter(description = "Download como anexo.", example = "false")
            @RequestParam(defaultValue = "false") boolean download,
            Authentication auth) {
        var rel = service.gerarBaixas(tipo, dataInicio, dataFim, modalidade,
                FormatoRelatorio.fromString(formato), resolveUsuarioId(auth));
        return toResponse(rel, download);
    }

    @GetMapping(value = "/bens/{bemId}/termo-responsabilidade", produces = {MEDIA_PDF, MEDIA_XLSX})
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'relatorios',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Termo de Responsabilidade e Guarda Patrimonial",
            description = "Emite o Termo de Responsabilidade individual conforme Decreto Estadual MT nº 194/2015, com identificação completa do bem, guardião e campos formais de assinatura. Requer permissão `relatorios:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Termo gerado com sucesso.",
                    content = {
                            @Content(mediaType = MEDIA_PDF, schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = MEDIA_XLSX, schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "404", description = "Bem patrimonial não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<byte[]> termoResponsabilidade(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2026-0001") @PathVariable String bemId,
            @Parameter(description = "Formato de saída.", example = "PDF", schema = @Schema(allowableValues = {"PDF", "XLSX"}, defaultValue = "PDF"))
            @RequestParam(defaultValue = "PDF") String formato,
            @Parameter(description = "Download como anexo.", example = "false")
            @RequestParam(defaultValue = "false") boolean download,
            Authentication auth) {
        var rel = service.gerarTermoResponsabilidade(bemId,
                FormatoRelatorio.fromString(formato), resolveUsuarioId(auth));
        return toResponse(rel, download);
    }

    @GetMapping(value = "/depreciacao/pcasp", produces = {MEDIA_PDF, MEDIA_XLSX})
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'relatorios',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Demonstrativo Contábil de Depreciação por Conta PCASP",
            description = "Consolida valor de aquisição, depreciação do período, depreciação acumulada e valor contábil líquido agrupados por conta contábil PCASP (NBC TSP 07 / MCASP / FIPLAN / TCE-MT). Requer permissão `relatorios:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Demonstrativo gerado com sucesso.",
                    content = {
                            @Content(mediaType = MEDIA_PDF, schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = MEDIA_XLSX, schema = @Schema(type = "string", format = "binary"))
                    })
    })
    public ResponseEntity<byte[]> depreciacaoPcasp(
            @Parameter(description = "Filtrar por ID da Unidade Gestora.") @RequestParam(required = false) Long unidadeGestoraId,
            @Parameter(description = "Competência de referência (YYYY-MM).", example = "2026-04") @RequestParam(required = false) String competencia,
            @Parameter(description = "Formato de saída.", example = "PDF", schema = @Schema(allowableValues = {"PDF", "XLSX"}, defaultValue = "PDF"))
            @RequestParam(defaultValue = "PDF") String formato,
            @Parameter(description = "Download como anexo.", example = "false")
            @RequestParam(defaultValue = "false") boolean download,
            Authentication auth) {
        var rel = service.gerarDepreciacaoPcasp(unidadeGestoraId, competencia,
                FormatoRelatorio.fromString(formato), resolveUsuarioId(auth));
        return toResponse(rel, download);
    }

    @GetMapping(value = "/inventarios/{inventarioId}/conclusivo", produces = {MEDIA_PDF, MEDIA_XLSX})
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'relatorios',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Relatório Conclusivo de Inventário Físico-Financeiro Anual",
            description = "Emite o relatório oficial de encerramento do inventário anual com indicadores executivos (encontrados, não localizados, divergências), detalhamento dos bens conferidos e assinaturas da Comissão de Inventário. Requer permissão `relatorios:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Relatório conclusivo gerado com sucesso.",
                    content = {
                            @Content(mediaType = MEDIA_PDF, schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = MEDIA_XLSX, schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "404", description = "Inventário não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<byte[]> inventarioConclusivo(
            @Parameter(description = "ID do inventário anual.", example = "1") @PathVariable Long inventarioId,
            @Parameter(description = "Formato de saída.", example = "PDF", schema = @Schema(allowableValues = {"PDF", "XLSX"}, defaultValue = "PDF"))
            @RequestParam(defaultValue = "PDF") String formato,
            @Parameter(description = "Download como anexo.", example = "false")
            @RequestParam(defaultValue = "false") boolean download,
            Authentication auth) {
        var rel = service.gerarInventarioConclusivo(inventarioId,
                FormatoRelatorio.fromString(formato), resolveUsuarioId(auth));
        return toResponse(rel, download);
    }

    @GetMapping(value = "/imoveis/analitico", produces = {MEDIA_PDF, MEDIA_XLSX})
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'relatorios',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Relatório Analítico de Bens Imóveis Georreferenciados",
            description = "Emite o relatório oficial do patrimônio imobiliário com matrícula, comarca, situação fundiária, áreas escriturada/geodésica e valor contábil (PDF ou XLSX). Requer permissão `relatorios:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Relatório de imóveis gerado com sucesso.",
                    content = {
                            @Content(mediaType = MEDIA_PDF, schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = MEDIA_XLSX, schema = @Schema(type = "string", format = "binary"))
                    })
    })
    public ResponseEntity<byte[]> imoveisAnalitico(
            @Parameter(description = "Filtrar por tipo de imóvel (TERRENO, EDIFICACAO, GLEBA, SALA_COMERCIAL, AREA_INSTITUCIONAL).")
            @RequestParam(required = false) String tipoImovel,
            @Parameter(description = "Filtrar por situação fundiária (REGULARIZADO, EM_REGULARIZACAO, POSSE, CEDIDO, INVADIDO).")
            @RequestParam(required = false) String situacaoFundiaria,
            @Parameter(description = "Formato de saída.", example = "PDF", schema = @Schema(allowableValues = {"PDF", "XLSX"}, defaultValue = "PDF"))
            @RequestParam(defaultValue = "PDF") String formato,
            @Parameter(description = "Download como anexo.", example = "false")
            @RequestParam(defaultValue = "false") boolean download,
            Authentication auth) {
        var rel = service.gerarImoveisAnalitico(tipoImovel, situacaoFundiaria,
                FormatoRelatorio.fromString(formato), resolveUsuarioId(auth));
        return toResponse(rel, download);
    }

    private ResponseEntity<byte[]> toResponse(RelatorioGerado rel, boolean download) {
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(rel.nomeArquivo(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(rel.formato().getMediaType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Report-Verification-Code", rel.codigoVerificacao())
                .body(rel.conteudo());
    }

    private String resolveUsuarioId(Authentication auth) {
        return auth != null && auth.getPrincipal() != null ? auth.getPrincipal().toString() : null;
    }
}
