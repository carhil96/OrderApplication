package com.example.app.products.domain

class ProductException(val code: Code, message: String) : RuntimeException(message) {
    enum class Code { INVALID_INPUT, NOT_FOUND, CONFLICT }
}
