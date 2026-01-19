package com.example.firstjava.repository;

import com.example.firstjava.model.UserKey;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserKeyRepository extends JpaRepository<UserKey, Long> {
}
