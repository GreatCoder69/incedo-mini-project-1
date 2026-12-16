package com.northstar.banking.identity;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<BankUser, UUID> {
    Optional<BankUser> findByEmail(String email);
}
