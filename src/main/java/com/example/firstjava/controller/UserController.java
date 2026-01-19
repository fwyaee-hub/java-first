package com.example.firstjava.controller;

import com.example.firstjava.model.User;
import com.example.firstjava.repository.UserRepository;
import com.example.firstjava.service.AuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class UserController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuditLogService auditLogService;

    @GetMapping("/profile")
    public String profile(Model model, Authentication authentication) {
        User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
        model.addAttribute("current_user", user);
        model.addAttribute("username", user.getUsername());
        model.addAttribute("email", user.getEmail());
        return "profile";
    }

    @GetMapping("/change_password")
    public String changePassword(Model model, Authentication authentication) {
        User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
        model.addAttribute("current_user", user);
        return "change_password";
    }

    @PostMapping("/change_password")
    public String changePasswordPost(@RequestParam("old_password") String oldPassword,
                                     @RequestParam("new_password") String newPassword,
                                     @RequestParam("captcha") String captcha,
                                     Authentication authentication,
                                     HttpServletRequest request,
                                     HttpSession session,
                                     RedirectAttributes redirectAttributes) {
        
        String sessionCaptcha = (String) session.getAttribute("captcha");
        if (sessionCaptcha == null || !sessionCaptcha.equalsIgnoreCase(captcha)) {
            redirectAttributes.addFlashAttribute("error", "验证码错误");
            return "redirect:/change_password";
        }

        User user = userRepository.findByUsername(authentication.getName()).orElseThrow();

        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            redirectAttributes.addFlashAttribute("error", "旧密码错误");
            return "redirect:/change_password";
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        auditLogService.logAction(user, "CHANGE_PASSWORD", "用户修改密码", request);

        redirectAttributes.addFlashAttribute("message", "密码修改成功！");
        return "redirect:/profile";
    }
}
