package com.buzzup.config;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// page addresses handled by React, so refreshing them works
@Controller
public class SpaController {
    @GetMapping({"/register", "/login", "/home", "/discover", "/profile", "/messages"})
    String page() { return "forward:/index.html"; }
}
