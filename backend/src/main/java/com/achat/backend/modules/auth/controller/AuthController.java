package com.achat.backend.modules.auth.controller;

import com.achat.backend.modules.auth.dto.AuthSessionResponse;
import com.achat.backend.modules.auth.dto.CsrfResponse;
import com.achat.backend.modules.auth.dto.LoginRequest;
import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import com.achat.backend.modules.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final CookieCsrfTokenRepository csrfTokenRepository;

    public AuthController(AuthService authService, CookieCsrfTokenRepository csrfTokenRepository) {
        this.authService = authService;
        this.csrfTokenRepository = csrfTokenRepository;
    }

    @GetMapping("/csrf")
    public CsrfResponse csrf(CsrfToken csrfToken) { return new CsrfResponse(csrfToken.getToken()); }

    @PostMapping("/login")
    public AuthSessionResponse login(@Valid @RequestBody LoginRequest loginRequest,
            HttpServletRequest request, HttpServletResponse response) {
        return authService.login(loginRequest.email(), loginRequest.password(), request, response);
    }

    @GetMapping("/me")
    public AuthSessionResponse currentUser(@AuthenticationPrincipal AuthUserPrincipal principal) {
        return principal == null ? null : authService.currentUser(principal);
    }

    @PostMapping("/logout")
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        csrfTokenRepository.saveToken(null, request, response);
    }
}
