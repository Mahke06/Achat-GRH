package com.achat.backend.modules.achat.controller;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/achats")
public class PingController {
    @GetMapping("/ping")
    public Map<String, String> ping() { return Map.of("status", "ok", "module", "achat-vente-stock"); }
}
