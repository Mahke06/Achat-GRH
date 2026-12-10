package com.achat.backend.modules.auth.dto;
import java.util.List;
public record AuthSessionResponse(Integer userId, String username, String email, List<String> roles, String accountValidationStatus) { }
