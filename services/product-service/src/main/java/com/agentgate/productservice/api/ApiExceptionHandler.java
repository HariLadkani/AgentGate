package com.agentgate.productservice.api;

import com.agentgate.productservice.domain.DuplicateSkuException;
import com.agentgate.productservice.domain.InsufficientStockException;
import com.agentgate.productservice.domain.ProductNotFoundException;
import com.agentgate.productservice.domain.ProductUnavailableException;
import com.agentgate.productservice.domain.ReservationConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ProductNotFoundException.class)
    public ProblemDetail notFound(ProductNotFoundException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Product not found");
        problem.setProperty("sku", ex.getSku());
        return problem;
    }

    @ExceptionHandler(DuplicateSkuException.class)
    public ProblemDetail duplicateSku(DuplicateSkuException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Duplicate SKU");
        problem.setProperty("sku", ex.getSku());
        return problem;
    }

    @ExceptionHandler(InsufficientStockException.class)
    public ProblemDetail insufficientStock(InsufficientStockException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Insufficient stock");
        if (ex.getSku() != null) {
            problem.setProperty("sku", ex.getSku());
        }
        problem.setProperty("available", ex.getAvailable());
        problem.setProperty("requested", ex.getRequested());
        return problem;
    }

    @ExceptionHandler(ProductUnavailableException.class)
    public ProblemDetail unavailable(ProductUnavailableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Product unavailable");
        problem.setProperty("sku", ex.getSku());
        return problem;
    }

    @ExceptionHandler(ReservationConflictException.class)
    public ProblemDetail reservationConflict(ReservationConflictException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Reservation conflict");
        problem.setProperty("orderId", ex.getOrderId());
        return problem;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail dataConflict(DataIntegrityViolationException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                "Request conflicts with existing product data, such as a duplicate SKU or a concurrent "
                        + "reservation for the same order. Retry the request.");
        problem.setTitle("Product conflict");
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail badRequest(IllegalArgumentException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid product request");
        return problem;
    }
}
