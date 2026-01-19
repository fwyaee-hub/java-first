package com.example.firstjava.service;

import com.example.firstjava.model.AuditLog;
import com.example.firstjava.model.User;
import com.example.firstjava.repository.AuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class AuditLogService {

    @Autowired
    private AuditLogRepository auditLogRepository;

    public void logAction(User user, String action, String details, HttpServletRequest request) {
        AuditLog log = new AuditLog();
        log.setUser(user);
        log.setUsername(user != null ? user.getUsername() : "System/Guest");
        log.setAction(action);
        log.setDetails(details);
        log.setIpAddress(request != null ? request.getRemoteAddr() : "Unknown");
        auditLogRepository.save(log);
    }
}
