package com.printflow.shop;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ShopRegistrationRequest(
        @NotBlank(message = "Shop name is required")
        @Size(max = 150)
        String shopName,

        @NotBlank(message = "Owner name is required")
        @Size(max = 150)
        String ownerName,

        @NotBlank(message = "Email is required")
        @Email(message = "Valid email is required")
        @Size(max = 191)
        String email,

        @NotBlank(message = "Mobile is required")
        @Size(max = 30)
        String mobile,

        @NotBlank(message = "Address is required")
        @Size(max = 500)
        String address,

        @NotBlank(message = "City is required")
        @Size(max = 100)
        String city,

        @NotBlank(message = "State is required")
        @Size(max = 100)
        String state,

        @NotBlank(message = "Country is required")
        @Size(max = 100)
        String country,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 100, message = "Password must be at least 8 characters")
        String password,

        @NotBlank(message = "Confirm password is required")
        String confirmPassword
) {}
