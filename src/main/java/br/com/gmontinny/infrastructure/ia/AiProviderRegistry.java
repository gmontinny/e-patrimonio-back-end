package br.com.gmontinny.infrastructure.ia;

import br.com.gmontinny.application.ia.AiProviderPort;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Resolve o provedor de IA ativo conforme {@code ai.provider} ({@code ollama}, {@code gemini} ou {@code disabled}).
 */
@Component
public class AiProviderRegistry {

    private final String configuredProvider;
    private final AiProviderPort ollama;
    private final AiProviderPort gemini;
    private final AiProviderPort disabled;

    public AiProviderRegistry(
            @Value("${ai.provider:disabled}") String configuredProvider,
            @Qualifier("ollamaAiProvider") AiProviderPort ollama,
            @Qualifier("geminiAiProvider") AiProviderPort gemini,
            @Qualifier("disabledAiProvider") AiProviderPort disabled) {
        this.configuredProvider = configuredProvider == null ? "disabled" : configuredProvider.trim().toLowerCase(Locale.ROOT);
        this.ollama = ollama;
        this.gemini = gemini;
        this.disabled = disabled;
    }

    public AiProviderPort activeProvider() {
        return switch (configuredProvider) {
            case "ollama" -> ollama;
            case "gemini" -> gemini;
            default -> disabled;
        };
    }

    public String configuredProviderName() {
        return configuredProvider;
    }
}
