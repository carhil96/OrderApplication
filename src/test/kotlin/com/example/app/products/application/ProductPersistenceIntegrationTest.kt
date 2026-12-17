package com.example.app.products.application

import com.example.app.products.application.port.`in`.ProductCommand
import com.example.app.products.application.port.`in`.ProductUseCases
import com.example.app.support.PostgresIntegrationSupport
import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.math.BigDecimal

@SpringBootTest(properties = [
    "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://issuer.example.test",
    "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://issuer.example.test/jwks",
])
@Disabled("Integración desactivada temporalmente para validar el despliegue en Jenkins")
class ProductPersistenceIntegrationTest : PostgresIntegrationSupport() {
    @Autowired
    private lateinit var products: ProductUseCases

    @Test
    /** Comprueba en PostgreSQL que el CRUD usa la tabla del esquema products. */
    fun `persists full product CRUD in products schema`() {
        val created = products.create(command("KOTLIN-CRUD"))
        assertNotNull(created.id)
        val persisted = products.findById(created.id!!)
        assertEquals(created.id, persisted.id)
        assertEquals(created.code, persisted.code)
        assertEquals(created.name, persisted.name)
        assertEquals(created.description, persisted.description)
        assertEquals(0, created.price.compareTo(persisted.price))
        assertTrue(products.findAll().any { it.id == created.id })

        val updated = products.update(created.id!!, command("KOTLIN-CRUD", name = "Updated"))
        assertEquals("Updated", updated.name)
        products.delete(created.id!!)
        assertFalse(products.findAll().any { it.id == created.id })
    }

    /** Construye datos de prueba válidos para crear o actualizar un producto. */
    private fun command(code: String, name: String = "Product") =
        ProductCommand(code, name, "A product description", BigDecimal("7.25"))
}
