package com.example.app.products.domain

import java.math.BigDecimal

data class Product(
    val id: Long?,
    val code: String,
    val name: String,
    val description: String,
    val price: BigDecimal,
) {
    companion object {
        /** Construye un producto nuevo y comprueba sus reglas de negocio. */
        fun create(code: String, name: String, description: String, price: BigDecimal) =
            Product(null, code, name, description, price).validated()
    }

    /** Devuelve una copia con los datos modificados después de validar sus valores. */
    fun update(code: String, name: String, description: String, price: BigDecimal) =
        copy(code = code, name = name, description = description, price = price).validated()

    /** Rechaza códigos, nombres o descripciones vacíos y precios no positivos. */
    private fun validated(): Product {
        require(code.isNotBlank()) { "Product code must not be blank" }
        require(name.isNotBlank()) { "Product name must not be blank" }
        require(description.isNotBlank()) { "Product description must not be blank" }
        require(price > BigDecimal.ZERO) { "Product price must be greater than zero" }
        return this
    }
}
