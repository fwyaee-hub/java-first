package com.example.firstjava.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "shared_files")
public class SharedFile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "file_id")
    private File file;

    @ManyToOne
    @JoinColumn(name = "sender_id")
    private User sender;

    @ManyToOne
    @JoinColumn(name = "receiver_id")
    private User receiver;

    @Lob
    @Column(name = "encrypted_key", columnDefinition = "LONGBLOB")
    private byte[] encryptedKey;

    @Column(name = "shared_at")
    private LocalDateTime sharedAt = LocalDateTime.now();
}
