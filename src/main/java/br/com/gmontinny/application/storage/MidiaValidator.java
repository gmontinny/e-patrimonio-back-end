package br.com.gmontinny.application.storage;

import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Validação rigorosa de arquivos por inspeção de magic bytes (assinatura binária real),
 * limites de tamanho, cálculo SHA-256 e sanitização de nomes originais.
 */
public final class MidiaValidator {

    public static final long MAX_FOTO_BYTES = 2L * 1024 * 1024;   // 2 MB
    public static final long MAX_ANEXO_BYTES = 10L * 1024 * 1024; // 10 MB

    private MidiaValidator() {}

    public record ArquivoValidado(String contentType, String extensao, long tamanhoBytes, String sha256) {}

    public static ArquivoValidado validarFoto(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Arquivo de imagem vazio.");
        }
        if (bytes.length > MAX_FOTO_BYTES) {
            throw new IllegalArgumentException("Imagem excede o limite máximo permitido de 2 MB.");
        }
        DetectedType detected = detectMagicBytes(bytes);
        if (detected == null || !detected.isImage()) {
            throw new IllegalArgumentException(
                    "Formato de imagem não suportado ou assinatura binária inválida. Envie JPEG, PNG ou WEBP.");
        }
        return new ArquivoValidado(detected.contentType, detected.extensao, bytes.length, sha256Hex(bytes));
    }

    public static ArquivoValidado validarAnexo(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Arquivo de anexo vazio.");
        }
        if (bytes.length > MAX_ANEXO_BYTES) {
            throw new IllegalArgumentException("Anexo excede o limite máximo permitido de 10 MB.");
        }
        DetectedType detected = detectMagicBytes(bytes);
        if (detected == null) {
            throw new IllegalArgumentException(
                    "Formato de anexo não permitido ou assinatura binária adulterada. Aceito apenas PDF, JPEG, PNG ou WEBP.");
        }
        return new ArquivoValidado(detected.contentType, detected.extensao, bytes.length, sha256Hex(bytes));
    }

    public static String sanitizarNomeArquivo(String nomeOriginal, String fallbackExt) {
        if (nomeOriginal == null || nomeOriginal.isBlank()) {
            return "arquivo." + fallbackExt;
        }
        String base = nomeOriginal.replace('\\', '/');
        int idx = base.lastIndexOf('/');
        if (idx >= 0) {
            base = base.substring(idx + 1);
        }
        base = base.replace("..", "").replaceAll("[\\p{Cntrl}]", "").trim();
        if (base.isBlank()) {
            return "arquivo." + fallbackExt;
        }
        return base.length() > 255 ? base.substring(0, 255) : base;
    }

    public static String sanitizarSegmentoChave(String segmento) {
        if (segmento == null || segmento.isBlank()) return "item";
        return segmento.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao calcular SHA-256 do arquivo.", e);
        }
    }

    private static DetectedType detectMagicBytes(byte[] b) {
        // JPEG: FF D8 FF
        if (b.length >= 3
                && (b[0] & 0xFF) == 0xFF
                && (b[1] & 0xFF) == 0xD8
                && (b[2] & 0xFF) == 0xFF) {
            return DetectedType.JPEG;
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (b.length >= 8
                && (b[0] & 0xFF) == 0x89
                && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return DetectedType.PNG;
        }
        // WEBP: RIFF....WEBP
        if (b.length >= 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return DetectedType.WEBP;
        }
        // PDF: %PDF-
        if (b.length >= 5
                && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-') {
            return DetectedType.PDF;
        }
        return null;
    }

    private enum DetectedType {
        JPEG("image/jpeg", "jpg", true),
        PNG("image/png", "png", true),
        WEBP("image/webp", "webp", true),
        PDF("application/pdf", "pdf", false);

        final String contentType;
        final String extensao;
        final boolean image;

        DetectedType(String contentType, String extensao, boolean image) {
            this.contentType = contentType;
            this.extensao = extensao;
            this.image = image;
        }

        boolean isImage() { return image; }
    }
}
