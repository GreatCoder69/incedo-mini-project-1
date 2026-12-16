package com.northstar.banking.account;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, UUID> {
    @Query(value = """
        SELECT a.* FROM account a JOIN customer c ON a.customer_id = c.id
        JOIN app_user u ON c.user_id = u.id WHERE u.email = :email
        ORDER BY a.created_at, a.account_number
        """, nativeQuery = true)
    List<Account> findOwned(@Param("email") String email);
}
