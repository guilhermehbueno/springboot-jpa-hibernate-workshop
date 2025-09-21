# Hibernate Batching Troubleshooting Guide

## 🔧 Common Issues and Solutions

### 1. "Batching Not Working" - No Batch Operations Detected

#### Symptoms
```
Expected batches: [25, 25, 3]
Actual batches: []
SQL logs show individual INSERT statements
```

#### Root Causes & Solutions

**A) Batch size not configured**
```yaml
# ❌ Missing configuration
spring:
  jpa:
    # No batching properties

# ✅ Fix: Add batch configuration
spring:
  jpa:
    properties:
      hibernate.jdbc.batch_size: 25
```

**B) IDENTITY strategy preventing batching**
```kotlin
// ❌ Problem: IDENTITY strategy
@Entity
class User(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0
)

// ✅ Solution: Use SEQUENCE
@Entity
@SequenceGenerator(name = "user_seq", allocationSize = 50)
class User(
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "user_seq")
    var id: Long = 0
)
```

**C) Mixing different entity types**
```kotlin
// ❌ Problem: Mixed entities break batching
val mixed = listOf(user1, product1, user2, product2)
repository.saveAll(mixed)

// ✅ Solution: Batch same types together
repository.saveAll(users)
repository.saveAll(products)
```

**D) Database driver doesn't support batching**
```properties
# ✅ PostgreSQL: Enable rewrite
spring.datasource.hikari.data-source-properties.reWriteBatchedInserts=true

# ✅ MySQL: Enable batch rewrite
spring.datasource.hikari.data-source-properties.rewriteBatchedStatements=true
```

### 2. "Inconsistent Batch Sizes" - Unexpected Batch Grouping

#### Symptoms
```
Expected: [25, 25, 3]
Actual: [15, 10, 28]
```

#### Solutions

**A) Enable insert/update ordering**
```yaml
spring:
  jpa:
    properties:
      hibernate.order_inserts: true
      hibernate.order_updates: true
```

**B) Ensure entities have same structure**
```kotlin
// ❌ Problem: Different column sets
val user1 = User(name = "John", email = "john@test.com", phone = null)
val user2 = User(name = "Jane", email = "jane@test.com", phone = "123-456-7890")

// ✅ Solution: Consistent column sets or use order_inserts
```

### 3. "Memory Issues" - OutOfMemoryError During Batch Operations

#### Symptoms
```
java.lang.OutOfMemoryError: Java heap space
Processing large datasets (100k+ records)
```

#### Solutions

**A) Implement chunked processing**
```kotlin
// ❌ Problem: Loading everything at once
@Transactional
fun importAllUsers(users: List<User>) {
    repository.saveAll(users)  // 100k entities in memory!
}

// ✅ Solution: Process in chunks
@Transactional
fun importUsersInChunks(users: List<User>) {
    users.chunked(1000).forEach { chunk ->
        repository.saveAll(chunk)
        repository.flush()
        entityManager.clear()  // Free memory
    }
}
```

**B) Use stateless sessions for large imports**
```kotlin
@Service
class BulkImportService(private val sessionFactory: SessionFactory) {
    
    fun importLargeDataset(data: Sequence<User>) {
        sessionFactory.openStatelessSession().use { session ->
            data.chunked(1000).forEach { chunk ->
                chunk.forEach { session.insert(it) }
                session.connection.commit()
            }
        }
    }
}
```

### 4. "Performance Not Improved" - Batching Enabled But No Speed Gain

#### Symptoms
```
Batching is working (confirmed via logs)
But performance is same or worse than individual inserts
```

#### Diagnosis & Solutions

**A) Check batch size tuning**
```kotlin
// Test different batch sizes
@ParameterizedTest
@ValueSource(ints = [10, 25, 50, 100, 200])
fun testBatchSizePerformance(batchSize: Int) {
    // Set hibernate.jdbc.batch_size = batchSize
    val time = measureTimeMillis {
        repository.saveAll(createUsers(10000))
    }
    println("Batch size $batchSize: ${time}ms")
}
```

**B) Network latency may be hiding benefits**
```yaml
# For high-latency connections, increase batch size
spring:
  jpa:
    properties:
      hibernate.jdbc.batch_size: 100  # Higher for network overhead
```

**C) Database server configuration issues**
```sql
-- PostgreSQL: Check max_prepared_transactions
SHOW max_prepared_transactions;

-- MySQL: Check batch settings
SHOW VARIABLES LIKE '%batch%';
```

### 5. "Tests Failing" - Testcontainers or Test Environment Issues

#### Symptoms
```
Tests pass locally but fail in CI
HikariPool - Connection is not available
```

#### Solutions

**A) Container resource limits**
```kotlin
@Testcontainers
class BaseBatchTest {
    companion object {
        @Container
        val postgres = PostgreSQLContainer("postgres:16")
            .withDatabaseName("testdb")
            .withUsername("test")
            .withPassword("test")
            .withSharedMemorySize(512 * 1024 * 1024)  // 512MB shared memory
            .withCommand("postgres", "-c", "max_connections=200")
    }
}
```

**B) Connection pool configuration for tests**
```yaml
# test/resources/application-test.yml
spring:
  datasource:
    hikari:
      maximum-pool-size: 5
      minimum-idle: 1
      connection-timeout: 30000
      leak-detection-threshold: 60000
```

**C) Test execution mode**
```properties
# gradle.properties - for parallel execution issues
junit.jupiter.execution.parallel.mode.classes.default=same_thread
```

### 6. "Sequence Issues" - Gaps in ID Sequences

#### Symptoms
```
User IDs: 1, 2, 3, 53, 54, 55, 105, 106...
Large gaps in sequence values
```

#### Explanation & Solutions

**This is normal behavior!** Sequence allocation creates gaps:

```kotlin
// allocationSize = 50 means:
// - First batch allocates IDs 1-50
// - If only 3 entities saved, IDs 4-50 are "lost"
// - Next batch starts at 51

@SequenceGenerator(
    name = "user_seq",
    allocationSize = 50  // Trade-off: performance vs. gaps
)
```

**Reduce gaps if needed:**
```kotlin
@SequenceGenerator(
    name = "user_seq", 
    allocationSize = 10  // Smaller gaps, more DB calls
)
```

### 7. "Foreign Key Constraint Violations" - Batch Ordering Issues

#### Symptoms
```
org.hibernate.exception.ConstraintViolationException: 
could not execute batch; SQL [insert into order_items...]; 
constraint [fk_order_id]
```

#### Solutions

**A) Ensure parent entities are saved first**
```kotlin
// ❌ Problem: Children saved before parents
@Transactional
fun createOrderWithItems(order: Order, items: List<OrderItem>) {
    orderItemRepository.saveAll(items)  // May fail!
    orderRepository.save(order)
}

// ✅ Solution: Save parents first
@Transactional
fun createOrderWithItems(order: Order, items: List<OrderItem>) {
    val savedOrder = orderRepository.save(order)
    items.forEach { it.order = savedOrder }
    orderItemRepository.saveAll(items)
}
```

**B) Use cascade operations carefully**
```kotlin
@Entity
class Order(
    @OneToMany(
        mappedBy = "order",
        cascade = [CascadeType.PERSIST],  // Specific cascade
        fetch = FetchType.LAZY
    )
    var items: MutableList<OrderItem> = mutableListOf()
)
```

## 🔍 Debugging Techniques

### 1. Enable Detailed SQL Logging

```yaml
logging:
  level:
    org.hibernate.SQL: DEBUG
    org.hibernate.type.descriptor.sql.BasicBinder: TRACE
    net.ttddyy.dsproxy.listener: DEBUG
    
    # Show Hibernate statistics
    org.hibernate.stat: DEBUG
```

### 2. Custom Debug Listener

```kotlin
@Component
class DebugBatchListener : QueryExecutionListener {
    
    override fun afterQuery(execInfo: ExecutionInfo, queries: MutableList<QueryInfo>) {
        if (execInfo.isBatch) {
            logger.debug("BATCH executed: size=${execInfo.batchSize}, time=${execInfo.elapsedTime}ms")
            queries.forEach { query ->
                logger.debug("  SQL: ${query.query}")
            }
        }
    }
}
```

### 3. JVM Monitoring

```bash
# Monitor JVM during batch operations
jstat -gc -t [PID] 5s

# Memory allocation profiling
-XX:+PrintGCDetails -XX:+PrintGCTimeStamps

# Method profiling
java -XX:+PrintCompilation -XX:+UnlockDiagnosticVMOptions -XX:+PrintInlining
```

## 📊 Performance Profiling

### 1. Benchmark Template

```kotlin
@Component
class BatchBenchmark {
    
    fun benchmarkInserts() {
        val sizes = listOf(1000, 5000, 10000, 50000)
        val batchSizes = listOf(10, 25, 50, 100)
        
        sizes.forEach { dataSize ->
            batchSizes.forEach { batchSize ->
                val time = measureInsertTime(dataSize, batchSize)
                println("Size: $dataSize, Batch: $batchSize, Time: ${time}ms")
            }
        }
    }
    
    private fun measureInsertTime(dataSize: Int, batchSize: Int): Long {
        // Configure batch size
        System.setProperty("hibernate.jdbc.batch_size", batchSize.toString())
        
        return measureTimeMillis {
            val users = (1..dataSize).map { createUser(it) }
            repository.saveAll(users)
            repository.flush()
        }
    }
}
```

### 2. Database Query Analysis

```sql
-- PostgreSQL: Monitor active queries
SELECT pid, now() - pg_stat_activity.query_start AS duration, query 
FROM pg_stat_activity 
WHERE (now() - pg_stat_activity.query_start) > interval '5 minutes';

-- Check for lock contention
SELECT blocked_locks.pid AS blocked_pid,
       blocked_activity.usename AS blocked_user,
       blocking_locks.pid AS blocking_pid,
       blocking_activity.usename AS blocking_user,
       blocked_activity.query AS blocked_statement,
       blocking_activity.query AS current_statement_in_blocking_process
FROM pg_catalog.pg_locks blocked_locks
JOIN pg_catalog.pg_stat_activity blocked_activity ON blocked_activity.pid = blocked_locks.pid
JOIN pg_catalog.pg_locks blocking_locks ON blocking_locks.locktype = blocked_locks.locktype
JOIN pg_catalog.pg_stat_activity blocking_activity ON blocking_activity.pid = blocking_locks.pid
WHERE NOT blocked_locks.GRANTED;
```

## 🚀 Quick Fixes Checklist

When batching isn't working, check these in order:

1. **✅ Batch size configured?** `hibernate.jdbc.batch_size > 0`
2. **✅ Appropriate ID strategy?** Not using `IDENTITY` for inserts
3. **✅ Same entity types?** Not mixing different entities
4. **✅ Ordering enabled?** `order_inserts=true, order_updates=true`
5. **✅ Driver supports batching?** Database-specific properties set
6. **✅ Transaction boundaries?** Proper `@Transactional` scope
7. **✅ Memory management?** Using `flush()` and `clear()` for large datasets
8. **✅ Test environment?** Testcontainers properly configured

Following this checklist will resolve 90% of batching issues!