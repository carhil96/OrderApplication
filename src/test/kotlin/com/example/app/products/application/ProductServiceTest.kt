package com.example.app.products.application

import com.example.app.products.application.port.`in`.ProductCommand
import com.example.app.products.application.port.out.ProductStore
import com.example.app.products.domain.Product
import com.example.app.products.domain.ProductException
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class ProductServiceTest {
    private val store = MemoryProductStore()
    private val service = ProductService(store)

    @Test
    /** Comprueba que el servicio crea y actualiza productos válidos. */
    fun `creates and updates products with valid required fields`() {
        val saved = service.create(command())
        assertEquals(1L, saved.id)
        assertEquals("P-1", saved.code)
        val updated = service.update(saved.id!!, command(name = "New name", price = "3.25"))
        assertEquals("New name", updated.name)
        assertEquals(BigDecimal("3.25"), updated.price)
    }

    @Test
    /** Comprueba que el dominio rechaza textos vacíos y precios no positivos. */
    fun `rejects blank fields and non-positive prices`() {
        listOf(command(code = " "), command(name = ""), command(description = "\t"), command(price = "0"))
            .forEach { invalid ->
                val error = assertThrows(ProductException::class.java) { service.create(invalid) }
                assertEquals(ProductException.Code.INVALID_INPUT, error.code)
            }
    }

    @Test
    /** Comprueba el error para IDs inexistentes y la eliminación de un producto guardado. */
    fun `reports missing products and removes existing products`() {
        assertEquals(ProductException.Code.NOT_FOUND,
            assertThrows(ProductException::class.java) { service.findById(44) }.code)
        val created = service.create(command())
        service.delete(created.id!!)
        assertTrue(service.findAll().isEmpty())
    }

    /** Crea un comando configurable para los casos unitarios del servicio. */
    private fun command(
        code: String = "P-1", name: String = "Product", description: String = "Description", price: String = "1.50",
    ) = ProductCommand(code, name, description, BigDecimal(price))

    private class MemoryProductStore : ProductStore {
        private val records = linkedMapOf<Long, Product>()
        private var nextId = 1L

        /** Devuelve todos los productos guardados en memoria durante la prueba. */
        override fun findAll() = records.values.toList()

        /** Busca en memoria el producto cuyo ID coincide. */
        override fun findById(id: Long) = records[id]

        /** Devuelve en memoria los productos que coinciden con cualquiera de los IDs. */
        override fun findByIds(ids: Set<Long>) = ids.mapNotNull(records::get)

        /** Asigna un ID nuevo cuando hace falta y guarda el producto en memoria. */
        override fun save(product: Product): Product {
            val saved = product.copy(id = product.id ?: nextId++)
            records[saved.id!!] = saved
            return saved
        }
        /** Quita del almacenamiento temporal el producto indicado. */
        override fun delete(id: Long) { records.remove(id) }
    }
}
