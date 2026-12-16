package com.example.app.products.configuration

import com.example.app.products.application.ProductService
import com.example.app.products.application.port.`in`.ProductUseCases
import com.example.app.products.application.port.out.ProductStore
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
class ProductsConfiguration {
    @Bean
    /** Conecta el puerto de entrada de Productos con su servicio de aplicación. */
    fun productUseCases(store: ProductStore): ProductUseCases = ProductService(store)
}
