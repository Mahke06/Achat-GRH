package com.achat.backend.modules.auth.repository;

import java.util.List;
import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Repository;

@Repository
public class AuthUserRepository {
    private final JdbcTemplate jdbcTemplate;
    public AuthUserRepository(JdbcTemplate jdbcTemplate) { this.jdbcTemplate = jdbcTemplate; }

    public AuthUserPrincipal findByIdentifier(String email) {
        var users = jdbcTemplate.query(
            """
            SELECT u.id, u.username, u.email, u.password_hash, u.is_suspended, s.code AS account_status
            FROM users u
            JOIN statuts_validation_compte s ON s.id = u.administrative_validation_status_id
            WHERE LOWER(u.email) = LOWER(?) OR LOWER(u.username) = LOWER(?)
            """,
            (r, n) -> new UserRow(r.getInt("id"), r.getString("username"), r.getString("email"),
                r.getString("password_hash"), r.getBoolean("is_suspended"), r.getString("account_status")),
            email, email);
        if (users.isEmpty()) throw new UsernameNotFoundException("User not found");
        var user = users.getFirst();
        List<String> roles = jdbcTemplate.queryForList(
            "SELECT r.code FROM roles r JOIN user_roles ur ON ur.role_id = r.id WHERE ur.user_id = ? ORDER BY r.id",
            String.class, user.id());
        return new AuthUserPrincipal(user.id(), user.username(), user.email(), user.passwordHash(),
            user.suspended(), user.accountStatus(), roles);
    }

    public AuthUserPrincipal findById(Integer userId) {
        String email = jdbcTemplate.queryForObject("SELECT email FROM users WHERE id = ?", String.class, userId);
        return findByIdentifier(email);
    }

    private record UserRow(Integer id, String username, String email, String passwordHash, boolean suspended, String accountStatus) { }
}
