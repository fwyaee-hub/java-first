package com.example.firstjava.controller;

import com.example.firstjava.model.*;
import com.example.firstjava.repository.*;
import com.example.firstjava.service.AuditLogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

@Controller
public class AdminController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FileRepository fileRepository;

    @Autowired
    private SharedFileRepository sharedFileRepository;

    @Autowired
    private UserKeyRepository userKeyRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private AuditLogService auditLogService;

    @Value("${file.upload-dir}")
    private String uploadDir;

    @GetMapping("/admin")
    public String adminDashboard(Model model, Authentication authentication) {
        User currentUser = userRepository.findByUsername(authentication.getName()).orElseThrow();
        if (!currentUser.isAdmin()) {
            return "redirect:/upload";
        }

        List<User> users = userRepository.findAll();
        List<AuditLog> logs = auditLogRepository.findTop100ByOrderByTimestampDesc();

        long totalUsers = users.size();
        long totalFiles = fileRepository.count();

        long totalSizeBytes = 0;
        Map<String, Integer> fileTypes = new HashMap<>();
        List<File> allFiles = fileRepository.findAll();

        for (File file : allFiles) {
            Path filePath = Paths.get(uploadDir, file.getFilename());
            try {
                if (Files.exists(filePath)) {
                    totalSizeBytes += Files.size(filePath);
                }
            } catch (IOException e) {
                // Ignore
            }

            String ext = "other";
            int dotIndex = file.getFilename().lastIndexOf('.');
            if (dotIndex > 0) {
                ext = file.getFilename().substring(dotIndex + 1).toLowerCase();
            }
            fileTypes.put(ext, fileTypes.getOrDefault(ext, 0) + 1);
        }

        double totalSizeMb = Math.round((totalSizeBytes / (1024.0 * 1024.0)) * 100.0) / 100.0;

        Map<String, Object> stats = new HashMap<>();
        stats.put("total_users", totalUsers);
        stats.put("total_files", totalFiles);
        stats.put("total_size_mb", totalSizeMb);

        Map<String, Object> chartData = new HashMap<>();
        chartData.put("labels", new ArrayList<>(fileTypes.keySet()));
        chartData.put("counts", new ArrayList<>(fileTypes.values()));

        model.addAttribute("users", users);
        model.addAttribute("logs", logs);
        model.addAttribute("stats", stats);
        model.addAttribute("chart_data", chartData);
        model.addAttribute("current_user", currentUser);

        return "admin";
    }

    @PostMapping("/admin/delete_user/{id}")
    public String deleteUser(@PathVariable Long id, Authentication authentication, RedirectAttributes redirectAttributes, jakarta.servlet.http.HttpServletRequest request) {
        User currentUser = userRepository.findByUsername(authentication.getName()).orElseThrow();
        if (!currentUser.isAdmin()) {
            return "redirect:/upload";
        }

        if (currentUser.getId().equals(id)) {
            redirectAttributes.addFlashAttribute("error", "不能删除自己！");
            return "redirect:/admin";
        }

        User userToDelete = userRepository.findById(id).orElse(null);
        if (userToDelete == null) {
            redirectAttributes.addFlashAttribute("error", "用户不存在");
            return "redirect:/admin";
        }

        // Delete shared files
        sharedFileRepository.deleteBySenderOrReceiver(userToDelete, userToDelete);

        // Delete files
        List<File> files = fileRepository.findByOwner(userToDelete);
        for (File file : files) {
            Path filePath = Paths.get(uploadDir, file.getFilename());
            try {
                Files.deleteIfExists(filePath);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        fileRepository.deleteAll(files);

        // Delete user key
        if (userKeyRepository.existsById(userToDelete.getId())) {
            userKeyRepository.deleteById(userToDelete.getId());
        }

        // Delete user
        String username = userToDelete.getUsername();
        userRepository.delete(userToDelete);

        auditLogService.logAction(currentUser, "DELETE_USER", "Deleted user: " + username, request);

        redirectAttributes.addFlashAttribute("message", "用户已删除");
        return "redirect:/admin";
    }
}
