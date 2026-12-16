package com.example.app.products.application.port.out

import com.example.app.products.domain.Product

interface ProductStore {
    /** Lee todos los productos persistidos. */
    fun findAll(): List<Product>

    /** Busca el producto por ID y devuelve null cuando no existe. */
    fun findById(id: Long): Product?

    /** Recupera en una consulta los productos cuyos IDs coinciden con el conjunto recibido. */
    fun findByIds(ids: Set<Long>): List<Product>

    /** Inserta o actualiza un producto y devuelve su representación persistida. */
    fun save(product: Product): Product

    /** Borra el producto persistido con el ID indicado. */
    fun delete(id: Long)
}
