package com.example.firstjava.model;

import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name = "user_keys")
public class UserKey {
    @Id
    @Column(name = "user_id")
    private Long userId;

    @OneToOne
    @MapsId
    @JoinColumn(name = "user_id")
    private User user;

    @Lob
    @Column(name = "private_key", columnDefinition = "LONGBLOB")
    private byte[] privateKey;

    @Lob
    @Column(name = "public_key", columnDefinition = "LONGBLOB")
    private byte[] publicKey;
}
