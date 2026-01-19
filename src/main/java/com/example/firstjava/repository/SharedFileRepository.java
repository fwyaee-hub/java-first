package com.example.firstjava.repository;

import com.example.firstjava.model.SharedFile;
import com.example.firstjava.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface SharedFileRepository extends JpaRepository<SharedFile, Long> {
    List<SharedFile> findByReceiver(User receiver);
    Optional<SharedFile> findByReceiverAndFile_Filename(User receiver, String filename);
    Optional<SharedFile> findByIdAndReceiver(Long id, User receiver);
    void deleteBySenderOrReceiver(User sender, User receiver);
}
