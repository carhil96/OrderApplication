package com.example.app.products.adapters.`in`.graphql

import com.example.app.products.domain.ProductException
import graphql.ErrorClassification
import graphql.GraphQLError
import graphql.GraphqlErrorBuilder
import graphql.schema.DataFetchingEnvironment
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter
import org.springframework.stereotype.Component

@Component
class ProductGraphQlExceptionResolver : DataFetcherExceptionResolverAdapter() {
    /** Convierte errores de dominio de Productos a errores GraphQL con estado HTTP y código. */
    override fun resolveToSingleError(exception: Throwable, environment: DataFetchingEnvironment): GraphQLError? {
        val productException = generateSequence(exception) { it.cause }
            .filterIsInstance<ProductException>()
            .firstOrNull() ?: return null
        val (status, errorCode) = when (productException.code) {
            ProductException.Code.INVALID_INPUT -> 400 to ProductErrorCode.BAD_REQUEST
            ProductException.Code.NOT_FOUND -> 404 to ProductErrorCode.NOT_FOUND
            ProductException.Code.CONFLICT -> 409 to ProductErrorCode.CONFLICT
        }
        return GraphqlErrorBuilder.newError(environment)
            .message(productException.message ?: "Product operation failed")
            .errorType(errorCode)
            .extensions(mapOf("code" to errorCode.name, "httpStatus" to status))
            .build()
    }

    private enum class ProductErrorCode : ErrorClassification { BAD_REQUEST, NOT_FOUND, CONFLICT }
}
