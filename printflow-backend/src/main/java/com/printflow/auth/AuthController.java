package com.printflow.auth;

import com.printflow.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return ApiResponse.ok("Login successful", authService.loginShopUser(request, http.getRemoteAddr()));
    }

    @PostMapping("/platform/login")
    public ApiResponse<AuthResponse> platformLogin(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return ApiResponse.ok("Login successful", authService.loginPlatformAdmin(request, http.getRemoteAddr()));
    }

    @GetMapping("/me")
    public ApiResponse<PrintFlowPrincipal> me(@AuthenticationPrincipal PrintFlowPrincipal principal) {
        return ApiResponse.ok(principal);
    }
}
