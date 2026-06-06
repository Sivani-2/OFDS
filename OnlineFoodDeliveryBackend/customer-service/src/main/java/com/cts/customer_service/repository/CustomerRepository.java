package com.cts.customer_service.repository;

import com.cts.customer_service.model.Customer;
import com.cts.customer_service.model.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, String> {
    Optional<Customer> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);

    List<Customer> findByRole(Role role);

    List<Customer> findByActiveTrue();
}

