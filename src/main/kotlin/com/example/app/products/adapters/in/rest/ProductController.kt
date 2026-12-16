package com.example.app.products.adapters.`in`.rest

import com.example.app.products.application.port.`in`.ProductCommand
import com.example.app.products.application.port.`in`.ProductUseCases
import com.example.app.products.domain.Product
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.*
import java.math.BigDecimal

data class ProductRequest(val code: String, val name: String, val description: String, val price: BigDecimal)
data class ProductResponse(val id: Long, val code: String, val name: String, val description: String, val price: BigDecimal) {
    companion object {
        /** Adapta el producto del dominio al formato JSON de la API REST. */
        fun from(product: Product) = ProductResponse(product.id!!, product.code, product.name, product.description, product.price)
    }
}

@RestController
@RequestMapping("/api/products")
class ProductController(private val products: ProductUseCases) {
    @GetMapping
    /** Devuelve el catálogo completo como respuestas REST. */
    fun findAll() = products.findAll().map(ProductResponse::from)

    @GetMapping("/{id}")
    /** Devuelve la representación REST del producto solicitado. */
    fun findById(@PathVariable id: Long) = ProductResponse.from(products.findById(id))

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    /** Crea un producto desde el cuerpo JSON y responde con estado 201. */
    fun create(@RequestBody request: ProductRequest) = ProductResponse.from(products.create(request.toCommand()))

    @PutMapping("/{id}")
    /** Actualiza el producto indicado con los valores del cuerpo JSON. */
    fun update(@PathVariable id: Long, @RequestBody request: ProductRequest) =
        ProductResponse.from(products.update(id, request.toCommand()))

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    /** Elimina el producto solicitado y responde sin contenido. */
    fun delete(@PathVariable id: Long) = products.delete(id)

    /** Convierte la solicitud REST en el comando del caso de uso. */
    private fun ProductRequest.toCommand() = ProductCommand(code, name, description, price)
}

@RestControllerAdvice(assignableTypes = [ProductController::class])
class ProductExceptionHandler {
    @ExceptionHandler(com.example.app.products.domain.ProductException::class)
    /** Traduce errores de dominio a estados y cuerpos HTTP Problem Details. */
    fun handle(exception: com.example.app.products.domain.ProductException): ProblemDetail {
        val status = when (exception.code) {
            com.example.app.products.domain.ProductException.Code.INVALID_INPUT -> HttpStatus.BAD_REQUEST
            com.example.app.products.domain.ProductException.Code.NOT_FOUND -> HttpStatus.NOT_FOUND
            com.example.app.products.domain.ProductException.Code.CONFLICT -> HttpStatus.CONFLICT
        }
        return ProblemDetail.forStatusAndDetail(status, exception.message ?: "Product operation failed")
    }
}
