package com.example.workshop.jpa.repository.support

object BatchCapture {
    val insertBatches = mutableListOf<Int>()
    val updateBatches = mutableListOf<Int>()
    val deleteBatches = mutableListOf<Int>()

    // For single multi-row INSERT statements (driver-rewritten or app-generated)
    val multiRowInsertGroups = mutableListOf<Int>()
    // Optional: keep raw SQL statements if you want to inspect later
    val statements = mutableListOf<String>()

    fun reset() {
        insertBatches.clear()
        updateBatches.clear()
        deleteBatches.clear()
        multiRowInsertGroups.clear()
        statements.clear()
    }
}