package com.opsdesk.web;

import com.opsdesk.domain.User;
import com.opsdesk.dto.LoginRequest;
import com.opsdesk.dto.UserDetail;
import com.opsdesk.dto.UpdateOwnProfileRequest;
import com.opsdesk.security.CurrentUser;
import com.opsdesk.service.exception.AppException;
import com.opsdesk.service.UserService;
import com.opsdesk.service.mapper.Mappers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Authentication endpoints.
 *
 * <p>Login establishes a server-side session and stores the SecurityContext
 * inside it (so the same session cookie authenticates subsequent requests).
 * Logout invalidates the server session and clears the cookie.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Login, logout, current user")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final CookieCsrfTokenRepository csrfTokenRepository;
    private final UserService userService;

    public AuthController(AuthenticationManager authenticationManager,
                          SecurityContextRepository securityContextRepository,
                          CookieCsrfTokenRepository csrfTokenRepository,
                          UserService userService) {
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
        this.userService = userService;
    }

    @GetMapping("/csrf")
    @Operation(summary = "Get a CSRF token for browser requests.")
    public Map<String, String> csrf(CsrfToken csrfToken) {
        return Map.of("headerName", csrfToken.getHeaderName(), "token", csrfToken.getToken());
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate and start a server-side session.")
    public ResponseEntity<UserDetail> login(@Valid @RequestBody LoginRequest req,
                                            HttpServletRequest request,
                                            HttpServletResponse response) {
        Authentication auth;
        try {
            auth = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(req.email(), req.password()));
        } catch (org.springframework.security.core.AuthenticationException ex) {
            throw new AppException(org.springframework.http.HttpStatus.UNAUTHORIZED,
                    "Invalid credentials", "Email or password is incorrect.");
        }
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(auth);
        SecurityContextHolder.setContext(ctx);
        request.getSession(true);
        request.changeSessionId();
        securityContextRepository.saveContext(ctx, request, response);
        csrfTokenRepository.saveToken(null, request, response);

        User user = (User) ((com.opsdesk.security.OpsUserDetailsService.OpsUserDetails) auth.getPrincipal())
                .getPrincipal().user();
        return ResponseEntity.ok(Mappers.toDetail(user));
    }

    @PostMapping("/logout")
    @Operation(summary = "Invalidate the current session.")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest request,
                                                       HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        csrfTokenRepository.saveToken(null, request, response);
        return ResponseEntity.ok(Map.of("status", "logged_out"));
    }

    @GetMapping("/me")
    @Operation(summary = "Get the currently authenticated user.")
    @SecurityRequirement(name = "cookieAuth")
    public UserDetail me() {
        return Mappers.toDetail(CurrentUser.require());
    }

    @PutMapping("/profile")
    @Operation(summary = "Update the current user's name and email.")
    @SecurityRequirement(name = "cookieAuth")
    public UserDetail updateProfile(@Valid @RequestBody UpdateOwnProfileRequest req) {
        return Mappers.toDetail(userService.updateOwnProfile(req));
    }
}
