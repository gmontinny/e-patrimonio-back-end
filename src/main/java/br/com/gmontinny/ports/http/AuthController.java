package br.com.gmontinny.ports.http;

import br.com.gmontinny.application.identity.AuthService;
import br.com.gmontinny.application.identity.PasswordResetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticação", description = "Login por CPF e senha, renovação de sessão com rotação de refresh token, logout com blacklist em Redis e recuperação segura de senha.")
public class AuthController {

    private final AuthService auth;
    private final PasswordResetService passwordReset;

    public AuthController(AuthService auth, PasswordResetService passwordReset) {
        this.auth = auth;
        this.passwordReset = passwordReset;
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(
            summary = "Autenticar usuário",
            description = "Valida CPF e senha (BCrypt) de uma conta ativa e retorna um par de tokens: `accessToken` JWT (15 min) e `refreshToken` (7 dias). Endpoint público.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Autenticação realizada com sucesso."),
            @ApiResponse(responseCode = "401", description = "CPF ou senha inválidos, ou conta inativa.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Campos obrigatórios ausentes ou em branco.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest req) {
        var pair = auth.login(req.cpf(), req.password());
        var body = new TokenResponse(pair.accessToken(), pair.refreshToken());
        body.add(linkTo(methodOn(AuthController.class).refresh(null)).withRel("refresh"));
        body.add(linkTo(methodOn(AuthController.class).logout(null)).withRel("logout"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    @PostMapping("/refresh")
    @SecurityRequirements
    @Operation(
            summary = "Renovar access token",
            description = "Emite um novo par `accessToken` + `refreshToken` com **rotação automática**. O refresh token consumido é invalidado imediatamente; sua reutilização revoga a sessão. Endpoint público.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tokens renovados com sucesso."),
            @ApiResponse(responseCode = "401", description = "Refresh token inválido, expirado ou já utilizado.", content = @Content(mediaType = "application/problem+json")),
            @ApiResponse(responseCode = "422", description = "Refresh token ausente.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<TokenResponse> refresh(@Valid @RequestBody RefreshRequest req) {
        var pair = auth.refresh(req.refreshToken());
        var body = new TokenResponse(pair.accessToken(), pair.refreshToken());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    @PostMapping("/logout")
    @Operation(
            summary = "Encerrar sessão (logout)",
            description = "Revoga o refresh token informado e registra o usuário na **blacklist do Redis** por 15 minutos, invalidando imediatamente o `accessToken` vigente.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Sessão encerrada com sucesso."),
            @ApiResponse(responseCode = "422", description = "Refresh token ausente.", content = @Content(mediaType = "application/problem+json"))
    })
    ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest req) {
        auth.logout(req.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/forgot-password")
    @SecurityRequirements
    @Operation(
            summary = "Solicitar recuperação segura de senha",
            description = "Gera token criptográfico de uso único (TTL 15 min no Redis com rate limit estrito) e envia o link de redefinição para o e-mail cadastrado. Retorna sempre `202 Accepted` genérico para impedir enumeração de CPFs. Endpoint público.")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Solicitação aceita. Se o CPF estiver ativo, as instruções serão enviadas ao e-mail cadastrado."),
            @ApiResponse(responseCode = "422", description = "CPF ausente.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Map<String, String>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest req,
            HttpServletRequest httpReq) {
        String ip = httpReq != null ? httpReq.getRemoteAddr() : "unknown";
        passwordReset.requestReset(req.cpf(), ip);
        return ResponseEntity.accepted().body(Map.of(
                "message", "Se o CPF informado corresponder a uma conta ativa, você receberá as instruções de redefinição por e-mail."));
    }

    @PostMapping("/reset-password")
    @SecurityRequirements
    @Operation(
            summary = "Redefinir senha com token de uso único",
            description = "Consome atomicamente o token no Redis, atualiza a senha (incrementando `version` para invalidar JWTs antigos), revoga refresh tokens ativos e audita no MongoDB sem registrar a senha ou o token. Endpoint público.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Senha redefinida com sucesso."),
            @ApiResponse(responseCode = "422", description = "Token inválido/expirado ou nova senha com menos de 6 caracteres.", content = @Content(mediaType = "application/problem+json"))
    })
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        passwordReset.resetPassword(req.token(), req.newPassword());
        return ResponseEntity.noContent().build();
    }

    @Schema(name = "ForgotPasswordRequest", description = "Solicitação de recuperação de senha.")
    public record ForgotPasswordRequest(
            @Schema(description = "CPF do usuário.", example = "12345678901")
            @NotBlank String cpf) {}

    @Schema(name = "ResetPasswordRequest", description = "Confirmação de redefinição de senha via token de uso único.")
    public record ResetPasswordRequest(
            @Schema(description = "Token opaco recebido por e-mail (uso único, TTL 15 min).", example = "abc123...")
            @NotBlank String token,
            @Schema(description = "Nova senha (mínimo 6 caracteres).", example = "NovaSenha@2026", format = "password")
            @NotBlank @Size(min = 6) String newPassword) {}

    @Schema(name = "LoginRequest", description = "Credenciais de acesso do usuário.")
    record LoginRequest(
            @Schema(description = "CPF do usuário (somente dígitos ou formato cadastrado).", example = "12345678901")
            @NotBlank String cpf,
            @Schema(description = "Senha da conta.", example = "SenhaForte@123", format = "password")
            @NotBlank String password) {}

    @Schema(name = "RefreshRequest", description = "Refresh token utilizado para renovação ou encerramento de sessão.")
    record RefreshRequest(
            @Schema(description = "Refresh token obtido no login ou na última renovação.", example = "dGhpcy1pcy1hLXJlZnJlc2gtdG9rZW4")
            @NotBlank String refreshToken) {}

    @Schema(name = "TokenResponse", description = "Par de tokens emitido após autenticação ou renovação.")
    static class TokenResponse extends RepresentationModel<TokenResponse> {
        @Schema(description = "JWT de acesso (Bearer) com validade de 15 minutos.", example = "eyJhbGciOiJIUzI1NiJ9...")
        public final String accessToken;
        @Schema(description = "Token opaco para renovação de sessão (validade de 7 dias, uso único).", example = "dGhpcy1pcy1hLXJlZnJlc2gtdG9rZW4")
        public final String refreshToken;

        TokenResponse(String accessToken, String refreshToken) {
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
        }
    }
}

