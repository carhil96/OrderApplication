package com.example.app.orders.adapters.in.rest;

import com.example.app.orders.domain.BusinessRuleException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduce los errores de dominio al contrato HTTP del adaptador. */
@RestControllerAdvice(assignableTypes = RestOrderController.class)
public class OrderExceptionHandler {
  @ExceptionHandler(BusinessRuleException.class)
  public ProblemDetail handleBusinessRule(BusinessRuleException exception) {
    HttpStatus status = switch (exception.code()) {
      case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
      case NOT_FOUND -> HttpStatus.NOT_FOUND;
      case CONFLICT -> HttpStatus.CONFLICT;
    };
    return ProblemDetail.forStatusAndDetail(status, exception.getMessage());
  }
}
