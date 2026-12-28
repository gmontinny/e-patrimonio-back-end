package br.com.gmontinny.application.relatorio;

import org.springframework.http.MediaType;

public enum FormatoRelatorio {
    PDF("application/pdf", "pdf"),
    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx");

    private final String mediaType;
    private final String extensao;

    FormatoRelatorio(String mediaType, String extensao) {
        this.mediaType = mediaType;
        this.extensao = extensao;
    }

    public String getMediaType() { return mediaType; }
    public MediaType toMediaType() { return MediaType.parseMediaType(mediaType); }
    public String getExtensao() { return extensao; }

    public static FormatoRelatorio fromString(String value) {
        if (value == null || value.isBlank()) return PDF;
        try {
            return FormatoRelatorio.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Formato inválido: '" + value + "'. Use PDF ou XLSX.");
        }
    }
}
