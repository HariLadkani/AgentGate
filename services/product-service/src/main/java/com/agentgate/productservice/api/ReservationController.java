package com.agentgate.productservice.api;

import com.agentgate.productservice.api.dto.ReservationResponse;
import com.agentgate.productservice.api.dto.ReserveStockRequest;
import com.agentgate.productservice.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reservations")
@Tag(name = "Stock reservations")
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    @Operation(summary = "Reserve stock for every line of an order, or none of them. Safe to retry with the same orderId.")
    public ReservationResponse reserve(@Valid @RequestBody ReserveStockRequest request) {
        return reservationService.reserve(request);
    }

    @DeleteMapping("/{orderId}")
    @Operation(summary = "Put an order's reserved stock back. Safe to retry.")
    public ResponseEntity<Void> release(@PathVariable UUID orderId) {
        reservationService.release(orderId);
        return ResponseEntity.noContent().build();
    }
}
