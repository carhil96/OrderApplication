package com.example.app.products.application.port.`in`

import com.example.app.products.domain.Product
import java.math.BigDecimal

data class ProductCommand(val code: String, val name: String, val description: String, val price: BigDecimal)

/** Proyección pública del catálogo para que otros contextos consulten productos sin recibir la entidad de dominio. */
data class ProductSnapshot(val id: Long, val name: String, val price: BigDecimal)

interface ProductUseCases : ProductCatalog {
    /** Devuelve todos los productos disponibles en el catálogo. */
    fun findAll(): List<Product>

    /** Busca un producto por identificador o informa que no existe. */
    fun findById(id: Long): Product

    /** Crea un producto a partir de los datos recibidos. */
    fun create(command: ProductCommand): Product

    /** Sustituye los datos de un producto existente por los recibidos. */
    fun update(id: Long, command: ProductCommand): Product

    /** Elimina el producto indicado si ninguna referencia de pedido lo impide. */
    fun delete(id: Long)
}

/** Contrato de lectura del catálogo que puede consumir el contexto de Orders. */
interface ProductCatalog {
    /** Devuelve los datos vigentes de los productos encontrados entre los IDs solicitados. */
    fun findByIds(ids: Set<Long>): List<ProductSnapshot>
}
