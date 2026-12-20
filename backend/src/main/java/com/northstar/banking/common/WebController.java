package com.northstar.banking.common;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
public class WebController {
    @GetMapping("/")
    public String login() { return "redirect:/login"; }

    @GetMapping({"/login", "/register", "/dashboard", "/admin", "/admin/reports", "/accounts/{id}"})
    public String spa() { return "forward:/index.html"; }

    @GetMapping("/api/v1/system")
    @ResponseBody
    public Map<String, Object> system(@Value("${bank.demo.enabled}") boolean demo) {
        return Map.of("name", "InceVault", "phase", 5, "demo", demo, "currency", "INR");
    }
}
