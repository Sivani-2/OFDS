package com.cts.MenuService_Management.repository;


import com.cts.MenuService_Management.entity.MenuItem;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public class MenuItemSpecification {

    private MenuItemSpecification() {}

    public static Specification<MenuItem> filter(
            Double minPrice,
            Double maxPrice,
            Boolean isVeg,
            String cuisineType,
            Boolean available,
            String pincode) {

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Always exclude soft-deleted records
            predicates.add(cb.isFalse(root.get("deleted")));

            if (minPrice != null)
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), minPrice));

            if (maxPrice != null)
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));

            if (isVeg != null)
                predicates.add(cb.equal(root.get("isVeg"), isVeg));

            if (cuisineType != null && !cuisineType.isBlank())
                predicates.add(cb.equal(
                        cb.lower(root.get("cuisineType")),
                        cuisineType.toLowerCase()
                ));

            if (available != null)
                predicates.add(cb.equal(root.get("available"), available));

            if (pincode != null && !pincode.isBlank())
                predicates.add(cb.equal(root.get("pincode"), pincode));

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}