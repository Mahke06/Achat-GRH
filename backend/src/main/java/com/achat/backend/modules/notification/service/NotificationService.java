package com.achat.backend.modules.notification.service;

import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Map;

@Service
public class NotificationService {
    private final JdbcTemplate jdbc;
    public NotificationService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Map<String, Object>> mine(AuthUserPrincipal actor) {
        return jdbc.queryForList("SELECT id, titre, message, lien, lue, created_at AS \"createdAt\" FROM notifications WHERE user_id=? ORDER BY created_at DESC LIMIT 50", actor.getId());
    }
    public Map<String, Object> unreadCount(AuthUserPrincipal actor) {
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE user_id=? AND lue=false", Integer.class, actor.getId());
        return Map.of("count", c == null ? 0 : c);
    }
    public void markRead(AuthUserPrincipal actor, Integer id) {
        jdbc.update("UPDATE notifications SET lue=true WHERE id=? AND user_id=?", id, actor.getId());
    }
    public void notifyRole(String roleCode, String titre, String message, String lien) {
        List<Integer> ids = jdbc.queryForList("""
            SELECT u.id FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
            WHERE r.code=?""", Integer.class, roleCode);
        for (Integer uid : ids) {
            jdbc.update("INSERT INTO notifications(user_id,titre,message,lien,lue,created_at) VALUES (?,?,?,?,false,NOW())", uid, titre, message, lien);
        }
    }
    public void notifyUser(Integer userId, String titre, String message, String lien) {
        if (userId == null) return;
        jdbc.update("INSERT INTO notifications(user_id,titre,message,lien,lue,created_at) VALUES (?,?,?,?,false,NOW())", userId, titre, message, lien);
    }
}
