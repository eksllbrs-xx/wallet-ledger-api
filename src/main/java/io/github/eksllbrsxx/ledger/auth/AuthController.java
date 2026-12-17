package io.github.eksllbrsxx.ledger.auth;

import io.github.eksllbrsxx.ledger.common.ApiException;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AuthService auth;
    private final UserRepository users;

    AuthController(AuthService auth, UserRepository users) {
        this.auth = auth;
        this.users = users;
    }

    /** Creates a customer account. Admins are only created from configuration (see {@link AdminSeeder}). */
    @PostMapping("/register")
    ResponseEntity<AuthDtos.UserResponse> register(@Valid @RequestBody AuthDtos.RegisterRequest request) {
        var user = auth.register(request.email(), request.password(), request.fullName(), UserRole.CUSTOMER);
        return ResponseEntity.created(URI.create("/api/auth/me")).body(AuthDtos.UserResponse.from(user));
    }

    @PostMapping("/login")
    TokenService.AccessToken login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        return auth.login(request.email(), request.password());
    }

    @GetMapping("/me")
    AuthDtos.UserResponse me(Authentication authentication) {
        var id = CurrentUser.from(authentication).id();
        return users.findById(id).map(AuthDtos.UserResponse::from).orElseThrow(() -> ApiException.notFound("The user"));
    }
}
