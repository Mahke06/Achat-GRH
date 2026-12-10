package com.achat.backend.modules.achat.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final JdbcTemplate jdbc;
    public AuditService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void log(Integer userId, String action, String documentType, Integer documentId, String details) {
        jdbc.update("INSERT INTO audit_logs(user_id, action, document_type, document_id, details, created_at) VALUES (?,?,?,?,?,NOW())",
                userId, action, documentType, documentId, details);
    }
}
