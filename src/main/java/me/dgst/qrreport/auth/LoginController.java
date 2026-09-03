package me.dgst.qrreport.auth;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LoginController {

    @GetMapping("/")
    String root(@AuthenticationPrincipal AppUserPrincipal principal) {
        if (principal == null) {
            return "redirect:/login";
        }
        return principal.role() == UserRole.ADMIN ? "redirect:/admin" : "redirect:/client";
    }

    @GetMapping("/login")
    String login(@AuthenticationPrincipal AppUserPrincipal principal) {
        if (principal != null) {
            return principal.role() == UserRole.ADMIN ? "redirect:/admin" : "redirect:/client";
        }
        return "auth/login";
    }
}
