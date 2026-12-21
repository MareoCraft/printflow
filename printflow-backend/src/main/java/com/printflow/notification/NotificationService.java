package com.printflow.notification;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

@Service
public class NotificationService {

    private final NotificationRepository repository;
    private final SimpMessagingTemplate messagingTemplate;

    public NotificationService(NotificationRepository repository,
                               SimpMessagingTemplate messagingTemplate) {
        this.repository = repository;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional
    public Notification notifyShop(Long shopId, String category, String title, String message,
                                   String referenceType, String referenceId) {
        Notification n = new Notification();
        n.setShopId(shopId);
        n.setRecipientType("SHOP");
        n.setCategory(category);
        n.setTitle(title);
        n.setMessage(message);
        n.setReferenceType(referenceType);
        n.setReferenceId(referenceId);
        n = repository.save(n);

        // Broadcast real-time update to shop-scoped STOMP topic
        messagingTemplate.convertAndSend("/topic/shops/" + shopId + "/events", Map.of(
                "id", n.getId(),
                "category", category,
                "title", title,
                "message", message,
                "referenceType", referenceType != null ? referenceType : "",
                "referenceId", referenceId != null ? referenceId : "",
                "timestamp", Instant.now().toString()
        ));
        return n;
    }
}
