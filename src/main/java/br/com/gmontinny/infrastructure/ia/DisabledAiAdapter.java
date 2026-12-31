package br.com.gmontinny.infrastructure.ia;

import br.com.gmontinny.application.ia.AiProviderPort;
import org.springframework.stereotype.Component;

/**
 * Provedor padrão quando {@code ai.provider=disabled}.
 * Permite operação 100% determinística (Radar CGE, RAG Normativo e classificação heurística PCASP)
 * sem dependência de LLM local ou em nuvem.
 */
@Component("disabledAiProvider")
public class DisabledAiAdapter implements AiProviderPort {

    @Override
    public String providerName() {
        return "disabled";
    }

    @Override
    public String modelName() {
        return "deterministic-only";
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public AiChatResponse chat(AiChatRequest request) {
        String resumo = (request.contextBlocks() == null || request.contextBlocks().isEmpty())
                ? "Nenhum contexto adicional encontrado."
                : String.join("\n\n", request.contextBlocks());
        return new AiChatResponse(
                "disabled",
                "deterministic-only",
                "[Modo determinístico — AI_PROVIDER=disabled] Configure AI_PROVIDER=ollama (local) ou "
                        + "AI_PROVIDER=gemini (Google Cloud) para síntese generativa completa.\n\n"
                        + "Evidências oficiais recuperadas pelo sistema:\n" + resumo,
                0,
                true
        );
    }

    @Override
    public AiChatResponse extractDocument(byte[] fileBytes, String mimeType, String systemPrompt, String userPrompt) {
        return new AiChatResponse(
                "disabled",
                "deterministic-only",
                "{\"aviso\":\"AI_PROVIDER=disabled. Ative AI_PROVIDER=ollama (qwen2.5vl:7b) ou AI_PROVIDER=gemini (gemini-2.5-flash) para extração multimodal de NF-e.\",\"tamanhoBytes\":"
                        + (fileBytes != null ? fileBytes.length : 0) + ",\"mimeType\":\"" + mimeType + "\"}",
                0,
                true
        );
    }
}
