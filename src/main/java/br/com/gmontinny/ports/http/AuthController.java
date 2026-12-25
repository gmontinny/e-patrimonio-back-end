package br.com.gmontinny.ports.http;

import br.com.gmontinny.application.identity.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService auth;

    AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest req) {
        var pair = auth.login(req.cpf(), req.password());
        var body = new TokenResponse(pair.accessToken(), pair.refreshToken());
        body.add(linkTo(methodOn(AuthController.class).refresh(null)).withRel("refresh"));
        body.add(linkTo(methodOn(AuthController.class).logout(null)).withRel("logout"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    @PostMapping("/refresh")
    ResponseEntity<TokenResponse> refresh(@Valid @RequestBody RefreshRequest req) {
        var pair = auth.refresh(req.refreshToken());
        var body = new TokenResponse(pair.accessToken(), pair.refreshToken());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest req) {
        auth.logout(req.refreshToken());
        return ResponseEntity.noContent().build();
    }

    record LoginRequest(@NotBlank String cpf, @NotBlank String password) {}
    record RefreshRequest(@NotBlank String refreshToken) {}

    static class TokenResponse extends RepresentationModel<TokenResponse> {
        public final String accessToken;
        public final String refreshToken;
        TokenResponse(String accessToken, String refreshToken) {
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
        }
    }
}
