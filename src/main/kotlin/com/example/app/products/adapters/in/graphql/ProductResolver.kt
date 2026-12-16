package com.example.app.products.adapters.`in`.graphql

import com.example.app.products.application.port.`in`.ProductCommand
import com.example.app.products.application.port.`in`.ProductUseCases
import com.example.app.products.domain.Product
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.MutationMapping
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.stereotype.Controller
import java.math.BigDecimal

data class ProductView(val id: Long, val code: String, val name: String, val description: String, val price: BigDecimal) {
    companion object {
        /** Adapta un producto del dominio al tipo que expone GraphQL. */
        fun from(product: Product) = ProductView(product.id!!, product.code, product.name, product.description, product.price)
    }
}
data class ProductInput(val code: String, val name: String, val description: String, val price: Double) {
    /** Convierte la entrada GraphQL en el comando de aplicación. */
    fun toCommand() = ProductCommand(code, name, description, BigDecimal.valueOf(price))
}

@Controller
class ProductResolver(private val products: ProductUseCases) {
    @QueryMapping
    @PreAuthorize("hasAuthority('ORDER_READ')")
    /** Resuelve la consulta GraphQL del catálogo para usuarios con permiso de lectura. */
    fun products() = products.findAll().map(ProductView::from)

    @QueryMapping
    @PreAuthorize("hasAuthority('ORDER_READ')")
    /** Resuelve la consulta GraphQL de un producto por ID. */
    fun productById(@Argument id: Long) = ProductView.from(products.findById(id))

    @MutationMapping
    @PreAuthorize("hasAuthority('ORDER_WRITE')")
    /** Crea un producto mediante la mutación GraphQL. */
    fun createProduct(@Argument input: ProductInput) = ProductView.from(products.create(input.toCommand()))

    @MutationMapping
    @PreAuthorize("hasAuthority('ORDER_WRITE')")
    /** Actualiza el producto indicado mediante la mutación GraphQL. */
    fun updateProduct(@Argument id: Long, @Argument input: ProductInput) =
        ProductView.from(products.update(id, input.toCommand()))

    @MutationMapping
    @PreAuthorize("hasAuthority('ORDER_WRITE')")
    /** Elimina el producto y devuelve true cuando la operación termina correctamente. */
    fun deleteProduct(@Argument id: Long): Boolean {
        products.delete(id)
        return true
    }
}
