package com.printflow.shop;

import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/shops/me")
public class ShopController {

    private final ShopService shopService;

    public ShopController(ShopService shopService) {
        this.shopService = shopService;
    }

    @GetMapping
    public ApiResponse<ShopService.ShopDto> getMyShop() {
        return ApiResponse.ok(shopService.getCurrentShop());
    }

    @PutMapping
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<ShopService.ShopDto> updateMyShop(
            @Valid @RequestBody ShopService.UpdateShopProfileRequest request,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        return ApiResponse.ok("Shop profile updated", shopService.updateCurrentShop(request, principal, http.getRemoteAddr()));
    }

    @GetMapping("/staff")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<List<ShopService.StaffDto>> listStaff() {
        return ApiResponse.ok(shopService.listStaff());
    }

    @GetMapping("/staff/{staffId}")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<ShopService.StaffDto> getStaffMember(@PathVariable Long staffId) {
        return ApiResponse.ok(shopService.getStaffMember(staffId));
    }

    @PostMapping("/staff")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ResponseEntity<ApiResponse<ShopService.StaffDto>> createStaff(
            @Valid @RequestBody ShopService.CreateStaffRequest request,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        var created = shopService.createStaff(request, principal, http.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Staff member created", created));
    }

    @GetMapping("/roles")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<List<ShopService.RoleDto>> listRoles() {
        return ApiResponse.ok(shopService.listRoles());
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<List<ShopPermission>> listPermissions() {
        return ApiResponse.ok(shopService.listAllPermissions());
    }
}
