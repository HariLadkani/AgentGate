package com.agentgate.productservice.persistence;

import com.agentgate.productservice.domain.ProductEntity;
import com.agentgate.productservice.domain.ProductStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<ProductEntity, UUID> {

    Optional<ProductEntity> findBySku(String sku);

    boolean existsBySku(String sku);

    Page<ProductEntity> findByStatus(ProductStatus status, Pageable pageable);
}
