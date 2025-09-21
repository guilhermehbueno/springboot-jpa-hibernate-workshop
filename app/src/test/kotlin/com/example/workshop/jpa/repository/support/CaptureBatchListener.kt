package com.example.workshop.jpa.repository.support

import net.ttddyy.dsproxy.ExecutionInfo
import net.ttddyy.dsproxy.QueryInfo
import net.ttddyy.dsproxy.listener.QueryExecutionListener

class CaptureBatchListener : QueryExecutionListener {
    override fun beforeQuery(execInfo: ExecutionInfo, queries: MutableList<QueryInfo>) {}

    override fun afterQuery(execInfo: ExecutionInfo, queries: MutableList<QueryInfo>) {
        if (queries.isEmpty()) return
        val raw = queries.first().query ?: return
        val sql = raw.trimStart()
        val lower = sql.lowercase()

        fun opOf(): SqlOp = when {
            lower.startsWith("insert") -> SqlOp.INSERT
            lower.startsWith("update") -> SqlOp.UPDATE
            lower.startsWith("delete") -> SqlOp.DELETE
            else -> SqlOp.OTHER
        }

        // A) True JDBC batch (addBatch/executeBatch)
        if (execInfo.isBatch) {
            when (opOf()) {
                SqlOp.INSERT -> BatchCapture.insertBatches += execInfo.batchSize
                SqlOp.UPDATE -> BatchCapture.updateBatches += execInfo.batchSize
                SqlOp.DELETE -> BatchCapture.deleteBatches += execInfo.batchSize
                else -> Unit
            }
            return
        }

        // B) Single multi-row INSERT (driver rewrote the batch or app built it)
        //    Count VALUES groups:  insert ... values (...),(...),(...)
        if (lower.startsWith("insert")) {
            val valuesIdx = lower.indexOf("values")
            if (valuesIdx >= 0) {
                val valuesPart = sql.substring(valuesIdx + "values".length)
                val groups = valuesPart.count { it == '(' }
                if (groups > 1) { // >1 means multi-row
                    BatchCapture.multiRowInsertGroups += groups
                    BatchCapture.statements += raw
                    return
                }
            }
        }

        // C) Single-statement DELETE with IN-list fan-out (not JDBC batch, but still grouped work)
        //    e.g. delete from users where id in (?, ?, ?, ...)
        if (lower.startsWith("delete") && lower.contains(" in (")) {
            // Count placeholders/values heuristically by counting '(' after " in " and commas inside
            val inIdx = lower.indexOf(" in (")
            if (inIdx >= 0) {
                val afterIn = sql.substring(inIdx + 4) // starts with " ("
                val parenStart = afterIn.indexOf('(')
                val parenEnd = afterIn.indexOf(')', startIndex = parenStart + 1)
                if (parenStart >= 0 && parenEnd > parenStart) {
                    val inside = afterIn.substring(parenStart + 1, parenEnd)
                    val count = if (inside.isBlank()) 0 else inside.count { it == ',' } + 1
                    // Not a JDBC batch, but useful if you want to assert grouped deletes
                    BatchCapture.deleteBatches += count
                    BatchCapture.statements += raw
                }
            }
        }
    }
}