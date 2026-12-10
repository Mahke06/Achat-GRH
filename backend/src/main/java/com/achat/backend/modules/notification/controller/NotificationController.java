package com.achat.backend.modules.notification.controller;
import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import com.achat.backend.modules.notification.service.NotificationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List; import java.util.Map;
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService service;
    public NotificationController(NotificationService service) { this.service = service; }
    @GetMapping public List<Map<String,Object>> mine(@AuthenticationPrincipal AuthUserPrincipal p){ return service.mine(p); }
    @GetMapping("/unread-count") public Map<String,Object> count(@AuthenticationPrincipal AuthUserPrincipal p){ return service.unreadCount(p); }
    @PostMapping("/{id}/read") public void read(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id){ service.markRead(p, id); }
}
