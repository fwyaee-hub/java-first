package com.example.firstjava.controller;

import com.example.firstjava.model.File;
import com.example.firstjava.model.User;
import com.example.firstjava.repository.FileRepository;
import com.example.firstjava.repository.UserRepository;
import com.example.firstjava.service.AuditLogService;
import com.example.firstjava.service.EncryptionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Controller
public class FileController {

    @Autowired
    private FileRepository fileRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EncryptionService encryptionService;

    @Autowired
    private AuditLogService auditLogService;

    @Value("${file.upload-dir}")
    private String uploadDir;

    private static final long QUOTA_LIMIT_MB = 100;
    private static final long QUOTA_LIMIT_BYTES = QUOTA_LIMIT_MB * 1024 * 1024;
    private static final List<String> ALLOWED_EXTENSIONS = Arrays.asList("txt", "pdf", "png", "jpg", "jpeg", "gif", "docx");

    @GetMapping("/upload")
    public String uploadPage(Model model, Authentication authentication) {
        User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
        List<File> files = fileRepository.findByOwner(user);
        
        long usedBytes = files.stream().mapToLong(f -> {
            java.io.File file = new java.io.File(uploadDir, f.getFilename());
            return file.exists() ? file.length() : 0;
        }).sum();
        
        double usedMb = Math.round(usedBytes / (1024.0 * 1024.0) * 100.0) / 100.0;
        double usagePercent = Math.min(100, Math.round((double) usedBytes / QUOTA_LIMIT_BYTES * 100.0 * 10.0) / 10.0);

        model.addAttribute("files", files);
        model.addAttribute("usedMb", usedMb);
        model.addAttribute("quotaMb", QUOTA_LIMIT_MB);
        model.addAttribute("usagePercent", usagePercent);
        model.addAttribute("current_user", user);

        return "upload";
    }

    @PostMapping("/upload")
    public String handleFileUpload(@RequestParam("file") MultipartFile file, Authentication authentication, RedirectAttributes redirectAttributes, HttpServletRequest request) {
        if (file.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "No file selected");
            return "redirect:/upload";
        }

        String filename = file.getOriginalFilename();
        String extension = "";
        int i = filename.lastIndexOf('.');
        if (i > 0) {
            extension = filename.substring(i + 1).toLowerCase();
        }
        
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            User user = userRepository.findByUsername(authentication.getName()).orElse(null);
            if (user != null) {
                auditLogService.logAction(user, "UPLOAD_FAILED", "Unsupported file type: " + filename, request);
            }
            redirectAttributes.addFlashAttribute("error", "File type not allowed");
            return "redirect:/upload";
        }

        try {
            User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
            byte[] content = file.getBytes();
            EncryptionService.EncryptionResult result = encryptionService.encrypt(content);

            Path uploadPath = Paths.get(uploadDir);
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }
            
            Path filePath = uploadPath.resolve(filename);
            Files.write(filePath, result.encryptedData);

            Optional<File> existingFile = fileRepository.findByOwner(user).stream()
                    .filter(f -> f.getFilename().equals(filename))
                    .findFirst();
            
            File fileRecord;
            if (existingFile.isPresent()) {
                fileRecord = existingFile.get();
                fileRecord.setUploadTime(java.time.LocalDateTime.now());
                auditLogService.logAction(user, "UPLOAD_FILE_OVERWRITE", "Overwrote file: " + filename, request);
            } else {
                fileRecord = new File();
                fileRecord.setFilename(filename);
                fileRecord.setOwner(user);
                auditLogService.logAction(user, "UPLOAD_FILE", "Uploaded file: " + filename, request);
            }
            fileRecord.setEncryptionKey(result.key);
            fileRecord.setHash(result.hash);
            fileRepository.save(fileRecord);

            redirectAttributes.addFlashAttribute("message", "File uploaded successfully");

        } catch (Exception e) {
            e.printStackTrace();
            redirectAttributes.addFlashAttribute("error", "Upload failed: " + e.getMessage());
        }

        return "redirect:/upload";
    }
    
    @GetMapping("/download/{id}")
    public ResponseEntity<ByteArrayResource> downloadFile(@PathVariable Long id, Authentication authentication, HttpServletRequest request) {
        try {
            User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
            File fileRecord = fileRepository.findById(id).orElse(null);
            
            if (fileRecord == null || !fileRecord.getOwner().getId().equals(user.getId())) {
                return ResponseEntity.notFound().build();
            }
            
            Path filePath = Paths.get(uploadDir, fileRecord.getFilename());
            if (!Files.exists(filePath)) {
                return ResponseEntity.notFound().build();
            }
            
            auditLogService.logAction(user, "DOWNLOAD_FILE", "Downloaded file: " + fileRecord.getFilename(), request);

            byte[] encryptedContent = Files.readAllBytes(filePath);
            byte[] decryptedContent = encryptionService.decrypt(encryptedContent, fileRecord.getEncryptionKey());
            
            ByteArrayResource resource = new ByteArrayResource(decryptedContent);
            
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileRecord.getFilename() + "\"")
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .contentLength(decryptedContent.length)
                    .body(resource);
            
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/verify_file/{filename}")
    public String verifyFile(@PathVariable String filename, Authentication authentication, RedirectAttributes redirectAttributes, HttpServletRequest request) {
        try {
            User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
            File fileRecord = fileRepository.findByFilenameAndOwner(filename, user).orElse(null);

            if (fileRecord == null) {
                redirectAttributes.addFlashAttribute("error", "File not found or access denied");
                return "redirect:/upload";
            }

            Path filePath = Paths.get(uploadDir, filename);
            if (!Files.exists(filePath)) {
                redirectAttributes.addFlashAttribute("error", "File not found on disk");
                return "redirect:/upload";
            }

            byte[] encryptedContent = Files.readAllBytes(filePath);
            StringBuilder sb = new StringBuilder();
            for (byte b : java.security.MessageDigest.getInstance("SHA-256").digest(encryptedContent)) {
                sb.append(String.format("%02x", b));
            }
            String currentHash = sb.toString();

            if (currentHash.equals(fileRecord.getHash())) {
                auditLogService.logAction(user, "VERIFY_FILE", "Verified file integrity: " + filename, request);
                redirectAttributes.addFlashAttribute("message", " Hash verified! File integrity is intact.");
            } else {
                auditLogService.logAction(user, "VERIFY_FILE_FAILED", "File integrity verification failed: " + filename, request);
                redirectAttributes.addFlashAttribute("error", " Hash verification failed! File may be tampered.");
            }

        } catch (Exception e) {
            e.printStackTrace();
            redirectAttributes.addFlashAttribute("error", "Verification failed: " + e.getMessage());
        }
        return "redirect:/upload";
    }

    @PostMapping("/delete/{id}")
    public String deleteFile(@PathVariable Long id, Authentication authentication, RedirectAttributes redirectAttributes, HttpServletRequest request) {
        User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
        File fileRecord = fileRepository.findById(id).orElse(null);

        if (fileRecord == null || !fileRecord.getOwner().getId().equals(user.getId())) {
             redirectAttributes.addFlashAttribute("error", "File not found or access denied");
             return "redirect:/upload";
        }

        try {
            Path filePath = Paths.get(uploadDir, fileRecord.getFilename());
            Files.deleteIfExists(filePath);
            fileRepository.delete(fileRecord);
            auditLogService.logAction(user, "DELETE_FILE", "Deleted file: " + fileRecord.getFilename(), request);
            redirectAttributes.addFlashAttribute("message", "File deleted successfully");
        } catch (Exception e) {
            e.printStackTrace();
            auditLogService.logAction(user, "DELETE_FILE_ERROR", "Error deleting file: " + e.getMessage(), request);
            redirectAttributes.addFlashAttribute("error", "Delete failed: " + e.getMessage());
        }

        return "redirect:/upload";
    }
}
