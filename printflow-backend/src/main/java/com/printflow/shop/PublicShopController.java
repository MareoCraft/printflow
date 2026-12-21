package com.printflow.shop;

import com.printflow.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/public/shops")
public class PublicShopController {

    private final ShopRegistrationService registrationService;

    public PublicShopController(ShopRegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<ShopRegistrationService.RegistrationResult>> register(
            @Valid @RequestBody ShopRegistrationRequest request,
            HttpServletRequest http) {
        var result = registrationService.register(request, http.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Shop registered and activated successfully", result));
    }
}
