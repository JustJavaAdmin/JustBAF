package com.justjava.justbaf.web;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.ui.Model;
@Controller
public class SessionHelpController {
    @GetMapping("/session/help")
    public String help(Model model) {
        model.addAttribute("detail","Your session expired or the security token changed. Sign in again, reopen the form and review the latest information. Your action has not been automatically retried.");
        return "experience-error";
    }
}
