package com.example.firstjava.controller;

import com.example.firstjava.model.File;
import com.example.firstjava.model.SharedFile;
import com.example.firstjava.model.User;
import com.example.firstjava.model.UserKey;
import com.example.firstjava.repository.FileRepository;
import com.example.firstjava.repository.SharedFileRepository;
import com.example.firstjava.repository.UserKeyRepository;
import com.example.firstjava.repository.UserRepository;
import com.example.firstjava.service.AuditLogService;
import com.example.firstjava.service.EncryptionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.annotation.PostConstruct;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.net.URLEncoder;
import java.util.List;

@Controller
public class SharingController {

    @Autowired
    private FileRepository fileRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SharedFileRepository sharedFileRepository;

    @Autowired
    private UserKeyRepository userKeyRepository;

    @Autowired
    private EncryptionService encryptionService;

    @Autowired
    private AuditLogService auditLogService;

    @Value("${file.upload-dir}")
    private String uploadDir;

    @PostConstruct
    public void init() {
        System.out.println("DEBUG: SharingController initialized.");
        System.out.println("DEBUG: uploadDir = '" + uploadDir + "'");
        try {
            if (uploadDir != null) {
                Path p = Paths.get(uploadDir, "11111.png");
                System.out.println("DEBUG: Startup check for 11111.png at " + p.toAbsolutePath() + " exists: " + Files.exists(p));
            } else {
                System.out.println("DEBUG: uploadDir is NULL");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @GetMapping("/share_file/{filename}")
    public String shareFilePage(@PathVariable String filename, Model model, Authentication authentication) {
        User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
        model.addAttribute("filename", filename);
        model.addAttribute("current_user", user);
        return "share_file";
    }

    @PostMapping("/share_file/{filename}")
    public String shareFilePost(@PathVariable String filename,
                                @RequestParam String username,
                                Authentication authentication,
                                RedirectAttributes redirectAttributes,
                                HttpServletRequest request) {
        User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
        
        User receiver = userRepository.findByUsername(username).orElse(null);
        if (receiver == null) {
            redirectAttributes.addFlashAttribute("error", "用户不存在");
            return "redirect:/share_file/" + filename;
        }

        UserKey senderKey = userKeyRepository.findById(user.getId()).orElse(null);
        UserKey receiverKey = userKeyRepository.findById(receiver.getId()).orElse(null);

        if (senderKey == null || receiverKey == null) {
            redirectAttributes.addFlashAttribute("error", "密钥丢失");
            return "redirect:/upload";
        }

        try {
            byte[] sharedSecret = encryptionService.performECDH(senderKey.getPrivateKey(), receiverKey.getPublicKey());
            byte[] derivedKey = encryptionService.hkdf(sharedSecret, null, "file sharing".getBytes(StandardCharsets.UTF_8), 32);

            File fileRecord = fileRepository.findByFilenameAndOwner(filename, user).orElse(null);
            if (fileRecord == null) {
                redirectAttributes.addFlashAttribute("error", "文件不存在");
                return "redirect:/upload";
            }

            byte[] encryptedFileKey = encryptionService.wrapKey(fileRecord.getEncryptionKey(), derivedKey);

            SharedFile sharedFile = new SharedFile();
            sharedFile.setFile(fileRecord);
            sharedFile.setSender(user);
            sharedFile.setReceiver(receiver);
            sharedFile.setEncryptedKey(encryptedFileKey);
            sharedFileRepository.save(sharedFile);

            auditLogService.logAction(user, "SHARE_FILE", "Shared file " + filename + " with " + username, request);

            redirectAttributes.addFlashAttribute("message", "文件分享成功");
            return "redirect:/upload";

        } catch (Exception e) {
            e.printStackTrace();
            auditLogService.logAction(user, "SHARE_FAILED", "Failed to share file " + filename + ": " + e.getMessage(), request);
            redirectAttributes.addFlashAttribute("error", "分享失败: " + e.getMessage());
            return "redirect:/share_file/" + filename;
        }
    }

    @GetMapping("/shared")
    public String sharedRedirect() {
        return "redirect:/shared_files";
    }

    @GetMapping("/shared_files")
    public String sharedFiles(Model model, Authentication authentication) {
        User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
        List<SharedFile> sharedFiles = sharedFileRepository.findByReceiver(user);
        model.addAttribute("files", sharedFiles);
        model.addAttribute("current_user", user);
        return "shared_files";
    }

    @GetMapping("/download_shared/{id}")
    public ResponseEntity<ByteArrayResource> downloadShared(@PathVariable Long id,
                                                          Authentication authentication,
                                                          HttpServletRequest request) {
        User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
        
        System.out.println("DEBUG: Request to download shared file ID: " + id + " by user: " + user.getUsername());

        SharedFile sf = sharedFileRepository.findByIdAndReceiver(id, user).orElse(null);
        if (sf == null) {
            System.out.println("DEBUG: SharedFile record not found or access denied.");
            return ResponseEntity.status(403).build();
        }

        try {
            UserKey receiverKey = userKeyRepository.findById(user.getId()).orElseThrow();
            UserKey senderKey = userKeyRepository.findById(sf.getSender().getId()).orElseThrow();

            byte[] sharedSecret = encryptionService.performECDH(receiverKey.getPrivateKey(), senderKey.getPublicKey());
            byte[] derivedKey = encryptionService.hkdf(sharedSecret, null, "file sharing".getBytes(StandardCharsets.UTF_8), 32);

            byte[] fileEncryptionKey = encryptionService.unwrapKey(sf.getEncryptedKey(), derivedKey);

            String filename = sf.getFile().getFilename();
            Path filePath = Paths.get(uploadDir, filename);
            
            System.out.println("DEBUG: Resolving file path: " + filePath.toAbsolutePath());
            
            if (!Files.exists(filePath)) {
                System.out.println("DEBUG: File does not exist on disk.");
                return ResponseEntity.notFound().build();
            }

            auditLogService.logAction(user, "DOWNLOAD_SHARED_FILE", "Downloaded shared file: " + filename, request);

            byte[] encryptedContent = Files.readAllBytes(filePath);
            byte[] decryptedContent = encryptionService.decrypt(encryptedContent, fileEncryptionKey);

            ByteArrayResource resource = new ByteArrayResource(decryptedContent);

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .contentLength(decryptedContent.length)
                    .body(resource);

        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/delete_shared/{id}")
    public String deleteShared(@PathVariable Long id, Authentication authentication, RedirectAttributes redirectAttributes, HttpServletRequest request) {
        User user = userRepository.findByUsername(authentication.getName()).orElseThrow();
        
        SharedFile sf = sharedFileRepository.findByIdAndReceiver(id, user).orElse(null);
        if (sf == null) {
            redirectAttributes.addFlashAttribute("error", "无权限删除该共享记录");
            return "redirect:/shared_files";
        }

        sharedFileRepository.delete(sf);
        auditLogService.logAction(user, "DELETE_SHARED_FILE", "Deleted shared file record for: " + sf.getFile().getFilename(), request);
        redirectAttributes.addFlashAttribute("message", "已删除共享文件记录");
        return "redirect:/shared_files";
    }
}
