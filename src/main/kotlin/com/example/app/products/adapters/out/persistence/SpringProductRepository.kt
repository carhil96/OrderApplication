package com.example.app.products.adapters.out.persistence

import org.springframework.data.jpa.repository.JpaRepository

interface SpringProductRepository : JpaRepository<ProductEntity, Long>
