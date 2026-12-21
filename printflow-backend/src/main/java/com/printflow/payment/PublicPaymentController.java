package com.printflow.payment;

import com.printflow.common.ApiResponse;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/public")
public class PublicPaymentController {

    private final PaymentService paymentService;

    public PublicPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    public record CreateOrderRequest(String idempotencyKey) {}
    public record VerifyPaymentRequest(String orderId, String paymentId, String signature) {}

    @GetMapping("/qr/{qrToken}/payment-options")
    public ApiResponse<PaymentService.PublicPaymentOptions> getOptions(@PathVariable String qrToken) {
        return ApiResponse.ok(paymentService.getPublicOptions(qrToken));
    }

    @PostMapping("/sessions/{sessionToken}/payments/order")
    public ApiResponse<Payment> createOrder(@PathVariable String sessionToken,
                                            @RequestBody CreateOrderRequest req) {
        return ApiResponse.ok("Payment order created",
                paymentService.createOnlineOrder(sessionToken, req.idempotencyKey()));
    }

    @PostMapping("/sessions/{sessionToken}/payments/verify")
    public ApiResponse<Payment> verify(@PathVariable String sessionToken,
                                       @RequestBody VerifyPaymentRequest req) {
        return ApiResponse.ok("Payment verified",
                paymentService.verifyOnlinePayment(sessionToken, req.orderId(), req.paymentId(), req.signature()));
    }
}
