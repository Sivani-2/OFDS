package com.cts.customer_service.repository;

import com.cts.customer_service.model.Customer;
import com.cts.customer_service.model.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, String> {

    //find using token
    Optional<RefreshToken> findByToken(String token);

    //find by customer
    Optional<RefreshToken> findByCustomer(Customer customer);

    @Modifying
    @Query("DELETE FROM RefreshToken r WHERE r.customer = :customer")
    void deleteByCustomer(Customer customer);
}