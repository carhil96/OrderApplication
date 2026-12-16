package com.example.app.products.adapters.out.persistence

import com.example.app.products.application.port.out.ProductStore
import com.example.app.products.domain.Product
import org.springframework.stereotype.Repository

@Repository
class JpaProductStore(private val repository: SpringProductRepository) : ProductStore {
    /** Lee las entidades JPA y las convierte en productos de dominio. */
    override fun findAll() = repository.findAll().map(ProductEntity::toDomain)

    /** Busca una entidad por ID y devuelve null si no está almacenada. */
    override fun findById(id: Long) = repository.findById(id).orElse(null)?.toDomain()

    /** Carga de una vez las entidades solicitadas y las adapta al dominio. */
    override fun findByIds(ids: Set<Long>) = repository.findAllById(ids).map(ProductEntity::toDomain)

    /** Convierte y guarda el producto, devolviendo la entidad persistida como dominio. */
    override fun save(product: Product) = repository.save(ProductEntity.from(product)).toDomain()

    /** Solicita a Spring Data que elimine la entidad identificada. */
    override fun delete(id: Long) {
        repository.deleteById(id)
        repository.flush()
    }
}
