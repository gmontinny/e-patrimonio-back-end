package br.com.gmontinny.ports.http;

import br.com.gmontinny.application.catalogo.CatalogoService;
import br.com.gmontinny.application.ia.AgentePatrimonialService;
import br.com.gmontinny.application.identity.AccountService;
import br.com.gmontinny.application.identity.AuthService;
import br.com.gmontinny.application.integracao.IntegracaoTceService;
import br.com.gmontinny.application.patrimonio.PatrimonioService;
import br.com.gmontinny.infrastructure.integracao.mt.AplicMtXsdValidator;
import jakarta.persistence.OptimisticLockException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.net.URI;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AuthService.InvalidCredentials.class)
    ProblemDetail invalidCredentials() {
        return problem(HttpStatus.UNAUTHORIZED, "credenciais-invalidas", "Credenciais inválidas");
    }

    @ExceptionHandler(AccountController.AccessDeniedException.class)
    ProblemDetail accessDenied() {
        return problem(HttpStatus.FORBIDDEN, "acesso-negado", "Acesso negado");
    }

    @ExceptionHandler({AccountService.AccountNotFound.class, AccountService.RoleNotFound.class,
            AccountService.RecursoNotFound.class, AccountService.PermissaoNotFound.class,
            CatalogoService.RecursoNaoEncontrado.class,
            PatrimonioService.BemNaoEncontrado.class,
            PatrimonioService.RecursoNaoEncontrado.class})
    ProblemDetail notFound(RuntimeException ex) {
        return problem(HttpStatus.NOT_FOUND, "nao-encontrado", ex.getMessage());
    }

    @ExceptionHandler(PatrimonioService.BemJaCadastrado.class)
    ProblemDetail conflict(PatrimonioService.BemJaCadastrado ex) {
        return problem(HttpStatus.CONFLICT, "ja-cadastrado", ex.getMessage());
    }

    @ExceptionHandler(OptimisticLockException.class)
    ProblemDetail conflict() {
        return problem(HttpStatus.CONFLICT, "conflito-versao",
                "O recurso foi modificado por outra operação. Recarregue e tente novamente.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validationError(MethodArgumentNotValidException ex) {
        var fields = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining(", "));
        var pd = problem(HttpStatus.UNPROCESSABLE_ENTITY, "dados-invalidos", "Dados de entrada inválidos");
        pd.setProperty("campos", fields);
        return pd;
    }

    @ExceptionHandler(IntegracaoTceService.RemessaNaoEncontrada.class)
    ProblemDetail remessaNaoEncontrada(IntegracaoTceService.RemessaNaoEncontrada ex) {
        return problem(HttpStatus.NOT_FOUND, "nao-encontrado", ex.getMessage());
    }

    @ExceptionHandler(IntegracaoTceService.RemessaComCriticas.class)
    ProblemDetail remessaComCriticas(IntegracaoTceService.RemessaComCriticas ex) {
        var pd = problem(HttpStatus.UNPROCESSABLE_ENTITY, "operacao-invalida", ex.getMessage());
        pd.setProperty("criticas", ex.getCriticas().stream()
                .map(c -> c.getSeveridade().name() + ": " + c.getMensagem())
                .toList());
        return pd;
    }

    @ExceptionHandler(AplicMtXsdValidator.XsdValidationException.class)
    ProblemDetail xsdInvalido(AplicMtXsdValidator.XsdValidationException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "dados-invalidos", ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail illegalState(IllegalStateException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "operacao-invalida", ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail illegalArgument(IllegalArgumentException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "dados-invalidos", ex.getMessage());
    }

    @ExceptionHandler(AgentePatrimonialService.AiRateLimitExceededException.class)
    ProblemDetail aiRateLimitExceeded(AgentePatrimonialService.AiRateLimitExceededException ex) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, "limite-ia-excedido", ex.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail maxUploadSize(MaxUploadSizeExceededException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "arquivo-muito-grande",
                "Arquivo excede o tamanho máximo permitido para upload (10 MB).");
    }

    private ProblemDetail problem(HttpStatus status, String type, String detail) {
        var pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create("https://gmontinny.com/erros/" + type));
        return pd;
    }
}
