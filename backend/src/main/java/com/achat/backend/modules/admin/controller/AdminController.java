package com.achat.backend.modules.admin.controller;
import com.achat.backend.modules.admin.service.AdminService;
import com.achat.backend.modules.auth.entity.AuthUserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService service;
    public AdminController(AdminService service){ this.service = service; }
    @GetMapping("/users") public List<Map<String,Object>> users(){ return service.users(); }
    @GetMapping("/roles") public List<Map<String,Object>> roles(){ return service.roles(); }
    @PostMapping("/users/{id}/roles") public Map<String,Object> setRoles(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable Integer id, @RequestBody Map<String,Object> b){
        @SuppressWarnings("unchecked") List<String> roles = (List<String>) b.getOrDefault("roles", List.of());
        return service.setUserRoles(p,id,roles);
    }
    @GetMapping("/parametres") public List<Map<String,Object>> params(){ return service.parametres(); }
    @PutMapping("/parametres/{cle}") public Map<String,Object> upsert(@AuthenticationPrincipal AuthUserPrincipal p, @PathVariable String cle, @RequestBody Map<String,Object> b){
        return service.upsertParam(p, cle, String.valueOf(b.get("valeur")));
    }
    @GetMapping("/audit-logs") public List<Map<String,Object>> audit(){ return service.auditLogs(); }
}
