package com.agentgate.productservice.persistence;

import com.agentgate.productservice.domain.StockReservationEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockReservationRepository extends JpaRepository<StockReservationEntity, UUID> {

    /** Locks the reservation so two concurrent release calls cannot both put the stock back. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from StockReservationEntity r where r.orderId = :orderId")
    Optional<StockReservationEntity> findForUpdate(@Param("orderId") UUID orderId);
}
