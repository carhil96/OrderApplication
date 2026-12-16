package com.example.app.products.adapters.out.persistence

import com.example.app.products.domain.Product
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.math.BigDecimal

@Entity
@Table(name = "products", schema = "products")
class ProductEntity(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @Column(nullable = false, unique = true, length = 100)
    var code: String = "",
    @Column(nullable = false, length = 200)
    var name: String = "",
    @Column(nullable = false, columnDefinition = "text")
    var description: String = "",
    @Column(nullable = false, precision = 19, scale = 4)
    var price: BigDecimal = BigDecimal.ZERO,
) {
    /** Convierte la fila JPA a un objeto del dominio sin exponer la entidad. */
    fun toDomain() = Product(id, code, name, description, price)

    companion object {
        /** Crea la entidad JPA equivalente al producto de dominio recibido. */
        fun from(product: Product) = ProductEntity(product.id, product.code, product.name, product.description, product.price)
    }
}
