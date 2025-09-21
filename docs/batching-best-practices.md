# Hibernate Batching Best Practices

## 🎯 Production Configuration

### Essential Settings

```yaml
spring:
  jpa:
    properties:
      # Core batching configuration
      hibernate.jdbc.batch_size: 25
      hibernate.order_inserts: true
      hibernate.order_updates: true
      hibernate.jdbc.batch_versioned_data: true
      
      # Memory and performance tuning
      hibernate.jdbc.fetch_size: 25
      hibernate.connection.provider_disables_autocommit: true
      
      # Sequence optimization (if using SEQUENCE strategy)
      hibernate.id.optimizer.pooled.preferred: pooled-lo
      
  datasource:
    hikari:
      # Connection pool optimization
      maximum-pool-size: 20
      minimum-idle: 5
      
      # PostgreSQL specific optimizations
      data-source-properties:
        reWriteBatchedInserts: true
        prepareThreshold: 1
        preparedStatementCacheQueries: 256
        preparedStatementCacheSizeMiB: 10
```

### Database-Specific Optimizations

#### PostgreSQL
```properties
# Enable batch rewriting
reWriteBatchedInserts=true
# Reduce parse overhead
prepareThreshold=1
# Statement caching
preparedStatementCacheQueries=256
```

#### MySQL
```properties
# Enable multi-value inserts
rewriteBatchedStatements=true
# Optimize for batches
useServerPrepStmts=true
cachePrepStmts=true
```

#### Oracle
```properties
# Enable batch processing
oracle.jdbc.batchSizeLimit=10000
oracle.net.CONNECT_TIMEOUT=30000
```

## 🚀 Performance Strategies

### 1. Choose the Right ID Strategy

```kotlin
// ✅ BEST: SEQUENCE with proper allocation
@Entity
@SequenceGenerator(
    name = "user_seq",
    sequenceName = "user_sequence", 
    allocationSize = 50  // Batch-friendly: fewer DB round-trips
)
class User(
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "user_seq")
    var id: Long = 0
)

// ⚠️ ACCEPTABLE: UUID if you must
@Entity
class User(
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID = UUID.randomUUID()
)

// ❌ AVOID: IDENTITY for high-volume inserts
@Entity
class User(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)  // Prevents batching!
    var id: Long = 0
)
```

### 2. Batch Size Tuning

```kotlin
// Start with reasonable defaults
hibernate.jdbc.batch_size=25

// For high-volume scenarios, test higher values
hibernate.jdbc.batch_size=50   // Good for most applications
hibernate.jdbc.batch_size=100  // For very high throughput
hibernate.jdbc.batch_size=500  // Extreme cases only
```

### 3. Optimize Entity Relationships

```kotlin
// ✅ GOOD: Batch-friendly relationships
@Entity
class Order(
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE)
    var id: Long = 0,
    
    // Use @JoinColumn for better batching
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    var customer: Customer? = null
)

// ❌ AVOID: Cascading that breaks batches
@Entity
class Order(
    @OneToMany(cascade = [CascadeType.ALL], fetch = FetchType.EAGER)  // Breaks batching
    var items: List<OrderItem> = mutableListOf()
)
```

## 📊 Monitoring and Observability

### 1. Enable Hibernate Statistics

```yaml
spring:
  jpa:
    properties:
      hibernate.generate_statistics: true
      hibernate.session.events.log.LOG_QUERIES_SLOWER_THAN_MS: 100
```

```kotlin
@Component
class HibernateStatsLogger {
    
    @EventListener
    fun logStats(event: ContextRefreshedEvent) {
        val sessionFactory = event.applicationContext
            .getBean(EntityManagerFactory::class.java)
            .unwrap(SessionFactory::class.java)
            
        val stats = sessionFactory.statistics
        logger.info("Batch stats - Inserts: ${stats.entityInsertCount}, Updates: ${stats.entityUpdateCount}")
    }
}
```

### 2. Custom Batch Monitoring

```kotlin
@Component
class BatchMetricsCollector : QueryExecutionListener {
    
    private val batchSizeHistogram = Timer.builder("hibernate.batch.size")
        .register(Metrics.globalRegistry)
    
    override fun afterQuery(execInfo: ExecutionInfo, queries: MutableList<QueryInfo>) {
        if (execInfo.isBatch) {
            batchSizeHistogram.record(execInfo.batchSize.toDouble(), TimeUnit.MILLISECONDS)
        }
    }
}
```

## ⚡ Advanced Optimization Techniques

### 1. Bulk Operations

```kotlin
// ✅ For large datasets, use bulk operations
@Modifying
@Query("UPDATE User u SET u.status = :status WHERE u.lastLogin < :date")
fun bulkUpdateInactiveUsers(@Param("status") status: String, @Param("date") date: LocalDateTime)

// ✅ Or use Hibernate's bulk insert
entityManager.createQuery("INSERT INTO UserArchive SELECT u FROM User u WHERE u.archived = true")
    .executeUpdate()
```

### 2. Stateless Sessions for Imports

```kotlin
@Service
class BulkImportService(private val sessionFactory: SessionFactory) {
    
    @Transactional
    fun importUsers(users: List<User>) {
        sessionFactory.openStatelessSession().use { session ->
            users.chunked(1000).forEach { batch ->
                batch.forEach { user ->
                    session.insert(user)
                }
                session.connection.commit()
            }
        }
    }
}
```

### 3. Partition Large Operations

```kotlin
@Service
class BatchProcessor {
    
    fun processLargeDataset(items: List<Item>) {
        items.chunked(1000).forEach { chunk ->
            processChunk(chunk)
        }
    }
    
    @Transactional
    private fun processChunk(chunk: List<Item>) {
        repository.saveAll(chunk)
        repository.flush()  // Force batch execution
        entityManager.clear()  // Free memory
    }
}
```

## 🛡️ Transaction Management

### 1. Optimal Transaction Boundaries

```kotlin
// ✅ GOOD: Proper transaction boundaries
@Transactional
fun importUsers(users: List<User>) {
    users.chunked(batchSize).forEach { batch ->
        userRepository.saveAll(batch)
        userRepository.flush()  // Execute batches within transaction
    }
}

// ❌ AVOID: Too many small transactions
fun importUsersSlowly(users: List<User>) {
    users.forEach { user ->
        userService.saveUser(user)  // Each call = new transaction
    }
}
```

### 2. Read-Write Splitting

```yaml
# Primary datasource for writes (batching enabled)
spring:
  datasource:
    primary:
      jdbc-url: jdbc:postgresql://primary-db:5432/app
      hikari:
        data-source-properties:
          reWriteBatchedInserts: true
    
    # Read replica for queries
    replica:
      jdbc-url: jdbc:postgresql://replica-db:5432/app
      hikari:
        read-only: true
```

## 🔍 Testing Strategies

### 1. Performance Testing

```kotlin
@Test
fun `verify batch performance improvement`() {
    val users = (1..10000).map { createUser(it) }
    
    // Measure without batching
    val noBatchTime = measureTimeMillis {
        users.forEach { repository.save(it) }
    }
    
    // Measure with batching
    val batchTime = measureTimeMillis {
        repository.saveAll(users)
    }
    
    assertThat(batchTime).isLessThan(noBatchTime / 5)  // Expect 5x improvement
}
```

### 2. Batch Verification

```kotlin
@Test
fun `verify expected batch sizes`() {
    val users = (1..53).map { createUser(it) }
    
    withBatchCapture {
        repository.saveAll(users)
        repository.flush()
    }
    
    // With batch_size=25, expect: [25, 25, 3]
    assertThat(BatchCapture.insertBatches).containsExactly(25, 25, 3)
}
```

## 🚨 Common Anti-Patterns

### ❌ What NOT to Do

```kotlin
// DON'T: Mix entity types in single batch
repository.saveAll(listOf(user, product, order))  // Breaks batching

// DON'T: Use IDENTITY for high-volume inserts
@GeneratedValue(strategy = GenerationType.IDENTITY)  // No batching possible

// DON'T: Ignore transaction boundaries
users.forEach { userService.save(it) }  // Creates many small transactions

// DON'T: Forget to flush
repository.saveAll(largeList)  // May hold all in memory

// DON'T: Use inappropriate fetch strategies
@OneToMany(fetch = FetchType.EAGER)  // Can break batching

// DON'T: Cascade operations unnecessarily
@OneToMany(cascade = CascadeType.ALL)  // May prevent batching
```

## 🎯 Production Checklist

- [ ] **Batch size configured** (`hibernate.jdbc.batch_size`)
- [ ] **Ordering enabled** (`order_inserts`, `order_updates`)
- [ ] **Appropriate ID strategy** (SEQUENCE preferred)
- [ ] **Database driver optimized** (e.g., `reWriteBatchedInserts`)
- [ ] **Connection pool sized** appropriately
- [ ] **Statistics enabled** for monitoring
- [ ] **Transaction boundaries** optimized
- [ ] **Memory management** in place (flush + clear)
- [ ] **Performance tests** verify improvement
- [ ] **Monitoring** tracks batch effectiveness

Following these practices will ensure you get maximum benefit from Hibernate's batching capabilities in production environments.