package com.agentgate.orderservice.api;

import com.agentgate.orderservice.client.ProductServiceUnavailableException;
import com.agentgate.orderservice.client.StockReservationRejectedException;
import com.agentgate.orderservice.domain.InvalidOrderTransitionException;
import com.agentgate.orderservice.domain.OrderNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(OrderNotFoundException.class)
    public ProblemDetail notFound(OrderNotFoundException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Order not found");
        problem.setProperty("orderId", ex.getOrderId());
        return problem;
    }

    @ExceptionHandler(InvalidOrderTransitionException.class)
    public ProblemDetail conflict(InvalidOrderTransitionException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Invalid order transition");
        problem.setProperty("orderId", ex.getOrderId());
        problem.setProperty("currentStatus", ex.getCurrentStatus());
        problem.setProperty("attemptedStatus", ex.getAttemptedStatus());
        return problem;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail dataConflict(DataIntegrityViolationException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                "Request conflicts with an existing order. If you sent an Idempotency-Key, retry the same request.");
        problem.setTitle("Order conflict");
        return problem;
    }

    @ExceptionHandler(StockReservationRejectedException.class)
    public ProblemDetail stockRejected(StockReservationRejectedException ex) {
        HttpStatus status = ex.getProductServiceStatus() == HttpStatus.CONFLICT.value()
                ? HttpStatus.CONFLICT
                : HttpStatus.BAD_REQUEST;
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
        problem.setTitle("Products could not be reserved");
        if (ex.getSku() != null) {
            problem.setProperty("sku", ex.getSku());
        }
        if (ex.getAvailable() != null) {
            problem.setProperty("available", ex.getAvailable());
            problem.setProperty("requested", ex.getRequested());
        }
        return problem;
    }

    @ExceptionHandler(ProductServiceUnavailableException.class)
    public ProblemDetail productServiceUnavailable(ProductServiceUnavailableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "The product service did not respond. Retry with the same Idempotency-Key, or retry the cancel.");
        problem.setTitle("Product service unavailable");
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail badRequest(IllegalArgumentException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid order request");
        return problem;
    }
}
