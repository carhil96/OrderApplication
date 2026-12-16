package com.example.app.orders.domain;

public final class BusinessRuleException extends RuntimeException {
  public enum Code { INVALID_INPUT, NOT_FOUND, CONFLICT }
  private final Code code;
  public BusinessRuleException(Code code, String message) { super(message); this.code = code; }
  public Code code() { return code; }
}
