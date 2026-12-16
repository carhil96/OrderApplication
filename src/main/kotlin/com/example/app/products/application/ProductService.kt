package com.example.app.products.application

import com.example.app.products.application.port.`in`.ProductCommand
import com.example.app.products.application.port.`in`.ProductUseCases
import com.example.app.products.application.port.`in`.ProductSnapshot
import com.example.app.products.application.port.out.ProductStore
import com.example.app.products.domain.Product
import com.example.app.products.domain.ProductException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.transaction.annotation.Transactional

open class ProductService(private val store: ProductStore) : ProductUseCases {
    @Transactional(readOnly = true)
    /** Obtiene del puerto de persistencia todos los productos. */
    override fun findAll() = store.findAll()

    @Transactional(readOnly = true)
    /** Recupera un producto por ID o lanza un error de producto inexistente. */
    override fun findById(id: Long) = store.findById(id) ?: notFound(id)

    @Transactional(readOnly = true)
    /** Expone una lectura por lote con datos de catálogo independientes de la entidad Product. */
    override fun findByIds(ids: Set<Long>): List<ProductSnapshot> =
        if (ids.isEmpty()) emptyList() else store.findByIds(ids).map { ProductSnapshot(it.id!!, it.name, it.price) }

    @Transactional
    /** Valida el comando, lo convierte en producto de dominio y lo guarda. */
    override fun create(command: ProductCommand): Product = persist {
        Product.create(command.code, command.name, command.description, command.price)
    }

    @Transactional
    /** Carga el producto existente, aplica sus nuevos datos y persiste el cambio. */
    override fun update(id: Long, command: ProductCommand): Product {
        val existing = findById(id)
        return persist { existing.update(command.code, command.name, command.description, command.price) }
    }

    @Transactional
    /** Elimina el producto y traduce una restricción referencial a conflicto de negocio. */
    override fun delete(id: Long) {
        findById(id)
        try {
            store.delete(id)
        } catch (exception: DataIntegrityViolationException) {
            throw ProductException(ProductException.Code.CONFLICT, "Product $id is referenced and cannot be deleted")
        }
    }

    /** Construye y guarda el producto, traduciendo validaciones y duplicados a errores de dominio. */
    private fun persist(build: () -> Product): Product {
        val product = try {
            build()
        } catch (exception: IllegalArgumentException) {
            throw ProductException(ProductException.Code.INVALID_INPUT, exception.message ?: "Invalid product")
        }
        return try {
            store.save(product)
        } catch (exception: DataIntegrityViolationException) {
            throw ProductException(ProductException.Code.CONFLICT, "Product code already exists")
        }
    }

    /** Crea y lanza el error de dominio usado cuando no se encuentra el ID solicitado. */
    private fun notFound(id: Long): Nothing =
        throw ProductException(ProductException.Code.NOT_FOUND, "Product $id was not found")
}
