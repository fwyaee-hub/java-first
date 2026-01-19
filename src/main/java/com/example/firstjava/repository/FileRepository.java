package com.example.firstjava.repository;

import com.example.firstjava.model.File;
import com.example.firstjava.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface FileRepository extends JpaRepository<File, Long> {
    List<File> findByOwner(User owner);
    Optional<File> findByFilenameAndOwner(String filename, User owner);
    Optional<File> findByFilename(String filename);
}
