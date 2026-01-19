package com.example.firstjava.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "audit_logs")
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    private String username;
    private String action;
    
    @Column(length = 1024)
    private String details;
    
    @Column(name = "ip_address")
    private String ipAddress;
    
    private LocalDateTime timestamp = LocalDateTime.now();
}
