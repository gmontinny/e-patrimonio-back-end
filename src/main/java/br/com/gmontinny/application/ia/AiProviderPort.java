package br.com.gmontinny.application.ia;

import java.util.List;

/**
 * Porta plugável de provedor de IA Generativa (Clean Architecture).
 * Permite alternar via configuração entre:
 * - {@code ollama}: inferência 100% local/on-premise (soberania de dados públicos);
 * - {@code gemini}: Google Gemini API / Vertex AI (cloud corporativa com chave via Vault);
 * - {@code disabled}: modo determinístico sem chamadas externas.
 */
public interface AiProviderPort {

    String providerName();

    String modelName();

    boolean isAvailable();

    AiChatResponse chat(AiChatRequest request);

    AiChatResponse extractDocument(byte[] fileBytes, String mimeType, String systemPrompt, String userPrompt);

    record AiChatRequest(
            String systemPrompt,
            String userPrompt,
            boolean fastModel,
            List<String> contextBlocks
    ) {}

    record AiChatResponse(
            String provider,
            String model,
            String content,
            int estimatedTokens,
            boolean fallbackMode
    ) {}
}
