package com.example.firstjava.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "files")
public class File {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User owner;

    private String filename;
    private String hash;
    
    @Lob
    @Column(name = "encryption_key", columnDefinition = "LONGBLOB")
    private byte[] encryptionKey;

    @Lob
    @Column(name = "iv", columnDefinition = "LONGBLOB")
    private byte[] iv;

    @Column(name = "upload_time")
    private LocalDateTime uploadTime = LocalDateTime.now();
}
