package com.example.firstjava.controller;

import com.example.firstjava.model.User;
import com.example.firstjava.model.UserKey;
import com.example.firstjava.repository.UserKeyRepository;
import com.example.firstjava.repository.UserRepository;
import com.example.firstjava.service.AuditLogService;
import com.example.firstjava.service.EncryptionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.KeyPair;

@Controller
public class AuthController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserKeyRepository userKeyRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EncryptionService encryptionService;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private AuditLogService auditLogService;

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @PostMapping("/login")
    public String loginPost(@RequestParam String username, 
                            @RequestParam String password, 
                            @RequestParam String captcha, 
                            HttpServletRequest request, 
                            HttpSession session,
                            RedirectAttributes redirectAttributes) {
        
        String sessionCaptcha = (String) session.getAttribute("captcha");
        if (sessionCaptcha == null || !sessionCaptcha.equalsIgnoreCase(captcha)) {
            redirectAttributes.addFlashAttribute("error", "验证码错误");
            return "redirect:/login";
        }

        try {
            UsernamePasswordAuthenticationToken token = new UsernamePasswordAuthenticationToken(username, password);
            Authentication authentication = authenticationManager.authenticate(token);
            
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);

            User user = userRepository.findByUsername(username).orElseThrow();
            auditLogService.logAction(user, "LOGIN", "用户登录成功", request);
            
            return "redirect:/";

        } catch (AuthenticationException e) {
            User user = userRepository.findByUsername(username).orElse(null);
            if (user != null) {
                auditLogService.logAction(user, "LOGIN_FAILED", "密码错误", request);
            } else {
                auditLogService.logAction(null, "LOGIN_FAILED", "未知用户尝试登录: " + username, request);
            }
            redirectAttributes.addFlashAttribute("error", "用户名或密码错误");
            return "redirect:/login";
        }
    }

    @GetMapping("/logout")
    public String logout(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
             userRepository.findByUsername(auth.getName()).ifPresent(user -> 
                 auditLogService.logAction(user, "LOGOUT", "用户登出", request)
             );
        }
        SecurityContextHolder.clearContext();
        request.getSession().invalidate();
        return "redirect:/";
    }

    @GetMapping("/register")
    public String register() {
        return "register";
    }

    @PostMapping("/register")
    public String registerUser(@RequestParam String username, @RequestParam String password, @RequestParam String confirm_password, Model model, RedirectAttributes redirectAttributes) {
        if (!password.equals(confirm_password)) {
            model.addAttribute("error", "Passwords do not match");
            return "register";
        }
        if (userRepository.findByUsername(username).isPresent()) {
            model.addAttribute("error", "Username already exists");
            return "register";
        }

        try {
            User user = new User();
            user.setUsername(username);
            user.setPassword(passwordEncoder.encode(password));
            user.setAdmin(false); 
            user = userRepository.save(user);

            // Generate Keys
            KeyPair keyPair = encryptionService.generateKeyPair();
            UserKey userKey = new UserKey();
            userKey.setUser(user);
            // userKey.setUserId(user.getId());
            userKey.setPrivateKey(keyPair.getPrivate().getEncoded());
            userKey.setPublicKey(keyPair.getPublic().getEncoded());
            userKeyRepository.save(userKey);
            
            redirectAttributes.addFlashAttribute("message", "注册成功，请登录");

        } catch (Exception e) {
             e.printStackTrace();
             model.addAttribute("error", "Registration failed: " + e.getMessage());
             return "register";
        }

        return "redirect:/login";
    }
    
    @GetMapping("/")
    public String index(Model model, Authentication authentication) {
        if (authentication != null && authentication.isAuthenticated() && !"anonymousUser".equals(authentication.getName())) {
            User user = userRepository.findByUsername(authentication.getName()).orElse(null);
            model.addAttribute("current_user", user);
        }
        return "index";
    }
}
