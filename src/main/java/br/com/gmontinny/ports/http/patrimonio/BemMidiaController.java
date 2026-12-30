package br.com.gmontinny.ports.http.patrimonio;

import br.com.gmontinny.application.relatorio.RelatorioGerado;
import br.com.gmontinny.application.storage.ArquivoStoragePort;
import br.com.gmontinny.application.storage.MidiaService;
import br.com.gmontinny.domain.patrimonio.BemAnexo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/patrimonio/bens/{id}")
@Tag(name = "Patrimônio — Mídia e Anexos",
        description = "Upload, streaming autenticado e gestão de fotos principais e anexos documentais (NF, laudos de baixa, B.O., termos assinados) armazenados no Silo (S3-compatible), além da geração do Dossiê PDF Unificado.")
public class BemMidiaController {

    private final MidiaService midiaService;

    public BemMidiaController(MidiaService midiaService) {
        this.midiaService = midiaService;
    }

    // =========================================================================
    // Foto Principal do Bem
    // =========================================================================

    @PutMapping(value = "/imagem", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Enviar ou substituir foto principal do bem",
            description = "Armazena a foto do bem no Silo (S3) validando magic bytes (JPEG, PNG ou WEBP, máximo 2 MB), remove a foto anterior do storage e atualiza a chave em `bem_patrimonial.imagem`. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Foto atualizada com sucesso (retorna BemResponse com _links.imagem)."),
            @ApiResponse(responseCode = "404", description = "Bem patrimonial não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Arquivo inválido (magic bytes/formato/tamanho > 2 MB) ou bem já baixado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<BemPatrimonialController.BemResponse> uploadFoto(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id,
            @Parameter(description = "Arquivo de imagem (JPEG, PNG ou WEBP, até 2 MB).") @RequestPart("file") MultipartFile file) throws IOException {
        var result = midiaService.atualizarFotoBem(id, file.getBytes(), file.getOriginalFilename());
        return ResponseEntity.ok(BemPatrimonialController.toResponseStatic(result.bem()));
    }

    @GetMapping(value = "/imagem", produces = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE, "image/webp"})
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Visualizar foto principal do bem",
            description = "Faz streaming autenticado da foto principal armazenada no Silo com cabeçalhos `ETag` e `Cache-Control: private, max-age=3600`. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Imagem retornada com sucesso.",
                    content = {
                            @Content(mediaType = MediaType.IMAGE_JPEG_VALUE, schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = MediaType.IMAGE_PNG_VALUE, schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "image/webp", schema = @Schema(type = "string", format = "binary"))
                    }),
            @ApiResponse(responseCode = "404", description = "Bem ou foto não encontrados.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<byte[]> obterFoto(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id) {
        ArquivoStoragePort.StoredObject obj = midiaService.obterFotoBem(id);
        var builder = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(obj.contentType()))
                .cacheControl(CacheControl.maxAge(3600, TimeUnit.SECONDS).cachePrivate());
        if (obj.eTag() != null && !obj.eTag().isBlank()) {
            builder.eTag(obj.eTag());
        }
        return builder.body(obj.content());
    }

    @DeleteMapping("/imagem")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Remover foto principal do bem",
            description = "Remove o objeto da foto no Silo e limpa o campo `bem_patrimonial.imagem`. Bloqueado para bens baixados (`422`). Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Foto removida com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem ou foto não encontrados.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Bem já baixado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> removerFoto(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id) {
        midiaService.removerFotoBem(id);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // Anexos Documentais do Bem
    // =========================================================================

    @PostMapping(value = "/anexos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).UPDATE)")
    @Operation(summary = "Anexar documento ou foto adicional ao bem",
            description = "Envia um documento (PDF, JPEG, PNG ou WEBP, máximo 10 MB) para o Silo com validação de magic bytes e cálculo de SHA-256. Permitido inclusive em bens baixados para juntada de laudos/sindicâncias. Requer permissão `patrimonio:alterar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Anexo registrado com sucesso.",
                    headers = @Header(name = "Location", description = "URI de download do anexo.", schema = @Schema(type = "string"))),
            @ApiResponse(responseCode = "404", description = "Bem patrimonial não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Tipo de anexo inválido ou arquivo rejeitado pela validação de magic bytes/tamanho.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<AnexoResponse> uploadAnexo(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id,
            @Parameter(description = "Arquivo PDF ou imagem (até 10 MB).") @RequestPart("file") MultipartFile file,
            @Parameter(description = "Classificação documental do anexo.", example = "NOTA_FISCAL",
                    schema = @Schema(allowableValues = {"NOTA_FISCAL", "LAUDO_BAIXA", "BOLETIM_OCORRENCIA", "TERMO_ASSINADO", "FOTO_ADICIONAL", "OUTRO"}))
            @RequestParam("tipoAnexo") String tipoAnexo,
            @Parameter(description = "Descrição complementar do documento.", example = "NF-e 45920 emitida em 10/01/2026")
            @RequestParam(value = "descricao", required = false) String descricao,
            Authentication auth) throws IOException {
        BemAnexo.TipoAnexo tipo = parseTipoAnexo(tipoAnexo);
        BemAnexo salvo = midiaService.adicionarAnexo(id, tipo, descricao,
                file.getBytes(), file.getOriginalFilename(), resolveUsuarioId(auth));
        var uri = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{anexoId}/download").buildAndExpand(salvo.getId()).toUri();
        return ResponseEntity.created(uri).body(toAnexoResponse(salvo));
    }

    @GetMapping("/anexos")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Listar anexos documentais do bem",
            description = "Lista todos os anexos vinculados ao bem em ordem cronológica com metadados (tipo, tamanho, SHA-256) e links HATEOAS para download e geração do Dossiê PDF Unificado. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Lista de anexos retornada com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem patrimonial não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<CollectionModel<AnexoResponse>> listarAnexos(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id) {
        var items = midiaService.listarAnexos(id).stream().map(this::toAnexoResponse).toList();
        return ResponseEntity.ok(CollectionModel.of(items,
                linkTo(methodOn(BemMidiaController.class).listarAnexos(id)).withSelfRel(),
                linkTo(methodOn(BemMidiaController.class).dossiePdf(id, false, null)).withRel("dossie-pdf"),
                linkTo(methodOn(BemPatrimonialController.class).buscar(id)).withRel("bem")));
    }

    @GetMapping(value = "/anexos/{anexoId}/download",
            produces = {MediaType.APPLICATION_PDF_VALUE, MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE, "image/webp"})
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Baixar ou visualizar anexo do bem",
            description = "Faz streaming autenticado do anexo diretamente do Silo com `Content-Disposition`, `Content-Type`, `ETag` e `X-File-SHA256`. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Conteúdo binário do anexo retornado com sucesso."),
            @ApiResponse(responseCode = "404", description = "Anexo não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<byte[]> downloadAnexo(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id,
            @Parameter(description = "ID do anexo.", example = "1") @PathVariable Long anexoId,
            @Parameter(description = "Se true, envia Content-Disposition: attachment.", example = "false")
            @RequestParam(defaultValue = "false") boolean download) {
        var dl = midiaService.obterAnexoParaDownload(id, anexoId);
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(dl.anexo().getNomeOriginal(), StandardCharsets.UTF_8)
                .build();
        var builder = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(dl.anexo().getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-File-SHA256", dl.anexo().getSha256())
                .cacheControl(CacheControl.maxAge(3600, TimeUnit.SECONDS).cachePrivate());
        if (dl.object().eTag() != null && !dl.object().eTag().isBlank()) {
            builder.eTag(dl.object().eTag());
        }
        return builder.body(dl.object().content());
    }

    @GetMapping(value = "/anexos/dossie-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).READ)")
    @Operation(summary = "Gerar Dossiê PDF Unificado do bem (não-destrutivo)",
            description = "Combina sob demanda a ficha oficial do bem gerada pelo JasperReports com todos os anexos PDF vinculados no Silo em ordem cronológica, preservando 100% dos arquivos originais. Operação auditada no MongoDB. Requer permissão `patrimonio:consultar`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Dossiê PDF unificado gerado com sucesso.",
                    headers = @Header(name = "X-Report-Verification-Code", description = "Código de autenticidade SHA-256.", schema = @Schema(type = "string")),
                    content = @Content(mediaType = MediaType.APPLICATION_PDF_VALUE, schema = @Schema(type = "string", format = "binary"))),
            @ApiResponse(responseCode = "404", description = "Bem patrimonial não encontrado.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<byte[]> dossiePdf(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id,
            @Parameter(description = "Se true, força download como anexo.", example = "false")
            @RequestParam(defaultValue = "false") boolean download,
            Authentication auth) {
        RelatorioGerado dossie = midiaService.gerarDossiePdf(id, resolveUsuarioId(auth));
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(dossie.nomeArquivo(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Report-Verification-Code", dossie.codigoVerificacao())
                .body(dossie.conteudo());
    }

    @DeleteMapping("/anexos/{anexoId}")
    @PreAuthorize("@accountService.allowedByNome(authentication.principal,'patrimonio',T(br.com.gmontinny.application.identity.AccountService.Operation).DELETE)")
    @Operation(summary = "Remover anexo do bem",
            description = "Remove um anexo não-probatório de um bem ativo exigindo `version`. **Imutabilidade probatória:** bloqueado (`422`) para qualquer anexo de bem baixado ou documentos probatórios oficiais (`LAUDO_BAIXA`, `BOLETIM_OCORRENCIA`, `TERMO_ASSINADO`). Requer permissão `patrimonio:excluir`.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Anexo removido com sucesso."),
            @ApiResponse(responseCode = "404", description = "Bem ou anexo não encontrado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "409", description = "Conflito de versão.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Exclusão bloqueada por imutabilidade probatória.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> removerAnexo(
            @Parameter(description = "Número de tombamento do bem.", example = "PAT-2025-0001") @PathVariable String id,
            @Parameter(description = "ID do anexo.", example = "1") @PathVariable Long anexoId,
            @Parameter(description = "Versão atual do anexo.", example = "0") @RequestParam int version) {
        midiaService.removerAnexo(id, anexoId, version);
        return ResponseEntity.noContent().build();
    }

    private AnexoResponse toAnexoResponse(BemAnexo a) {
        var r = new AnexoResponse(
                a.getId(), a.getBemId(), a.getTipoAnexo().name(), a.getDescricao(),
                a.getObjectKey(), a.getNomeOriginal(), a.getContentType(),
                a.getTamanhoBytes(), a.getSha256(), a.getUploadedBy(), a.getUploadedAt(),
                a.getVersion());
        r.add(linkTo(methodOn(BemMidiaController.class).downloadAnexo(a.getBemId(), a.getId(), false)).withRel("download"));
        r.add(linkTo(methodOn(BemMidiaController.class).listarAnexos(a.getBemId())).withRel("anexos"));
        r.add(linkTo(methodOn(BemPatrimonialController.class).buscar(a.getBemId())).withRel("bem"));
        return r;
    }

    private static BemAnexo.TipoAnexo parseTipoAnexo(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("tipoAnexo obrigatório.");
        }
        try {
            return BemAnexo.TipoAnexo.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("tipoAnexo inválido: '" + value
                    + "'. Valores aceitos: NOTA_FISCAL, LAUDO_BAIXA, BOLETIM_OCORRENCIA, TERMO_ASSINADO, FOTO_ADICIONAL, OUTRO.");
        }
    }

    private static String resolveUsuarioId(Authentication auth) {
        return auth != null && auth.getPrincipal() != null ? auth.getPrincipal().toString() : null;
    }

    @Schema(name = "AnexoResponse", description = "Representação HATEOAS dos metadados de um anexo documental do bem.")
    public static class AnexoResponse extends RepresentationModel<AnexoResponse> {
        @Schema(description = "ID do anexo.", example = "1") public final Long id;
        @Schema(description = "Número de tombamento do bem.", example = "PAT-2025-0001") public final String bemId;
        @Schema(description = "Tipo documental.", example = "NOTA_FISCAL") public final String tipoAnexo;
        @Schema(description = "Descrição complementar.") public final String descricao;
        @Schema(description = "Chave imutável do objeto no Silo S3.") public final String objectKey;
        @Schema(description = "Nome original sanitizado.", example = "nota-fiscal-45920.pdf") public final String nomeOriginal;
        @Schema(description = "MIME type validado via magic bytes.", example = "application/pdf") public final String contentType;
        @Schema(description = "Tamanho em bytes.", example = "184320") public final long tamanhoBytes;
        @Schema(description = "Hash SHA-256 hexadecimal do conteúdo.", example = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855") public final String sha256;
        @Schema(description = "UUID do usuário que realizou o upload.") public final String uploadedBy;
        @Schema(description = "Instante UTC do upload.") public final Instant uploadedAt;
        @Schema(description = "Versão atual do registro.", example = "0") public final int version;

        public AnexoResponse(Long id, String bemId, String tipoAnexo, String descricao,
                             String objectKey, String nomeOriginal, String contentType,
                             long tamanhoBytes, String sha256, String uploadedBy,
                             Instant uploadedAt, int version) {
            this.id = id;
            this.bemId = bemId;
            this.tipoAnexo = tipoAnexo;
            this.descricao = descricao;
            this.objectKey = objectKey;
            this.nomeOriginal = nomeOriginal;
            this.contentType = contentType;
            this.tamanhoBytes = tamanhoBytes;
            this.sha256 = sha256;
            this.uploadedBy = uploadedBy;
            this.uploadedAt = uploadedAt;
            this.version = version;
        }
    }
}
