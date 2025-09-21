# Architecture Overview: Hibernate Batching Workshop

## 🏗️ System Architecture

This workshop demonstrates Hibernate batching through a carefully designed testing framework that observes and validates batch behavior in real-time.

```mermaid
graph TB
    subgraph "Spring Boot Application"
        A[Application.kt] --> B[UserRepository]
        B --> C[Entity Models]
        C --> D[UserIdentity<br/>IDENTITY Strategy]
        C --> E[UserSequence<br/>SEQUENCE Strategy] 
        C --> F[UserAssigned<br/>Manual ID Strategy]
    end
    
    subgraph "Testing Framework"
        G[BaseBatchTest] --> H[Testcontainers<br/>PostgreSQL]
        I[Test Classes] --> G
        I --> J[BatchCapture<br/>Monitoring]
        
        subgraph "Batch Observation"
            J --> K[CaptureBatchListener]
            K --> L[DsProxyListeners]
            L --> M[Datasource Proxy]
        end
    end
    
    subgraph "Database Layer"
        M --> N[HikariCP<br/>Connection Pool]
        N --> O[PostgreSQL<br/>Database]
    end
    
    style D fill:#ffcccc
    style E fill:#ccffcc  
    style F fill:#ccffcc
    style J fill:#ffffcc
```

## 🔄 Data Flow: From Entity to Database

### 1. Entity Creation & Repository Operations

```kotlin
// 1. Test creates entities
val users = (1..53).map { UserSequence(name = "User$it", email = "user$it@test.com") }

// 2. Repository operation triggered
userRepository.saveAll(users)

// 3. Hibernate processes entities based on ID strategy
```

### 2. Hibernate Processing Pipeline

```mermaid
sequenceDiagram
    participant T as Test
    participant R as Repository  
    participant H as Hibernate
    participant L as BatchListener
    participant DB as Database
    
    T->>R: saveAll(entities)
    R->>H: persist(entities)
    
    alt SEQUENCE Strategy
        H->>DB: SELECT nextval('sequence') (batch allocation)
        H->>H: Assign IDs to entities
        H->>H: Group into batches (order_inserts=true)
        H->>L: beforeQuery(batchInfo)
        H->>DB: executeBatch([INSERT statements])
        L->>L: Capture batch size
    else IDENTITY Strategy  
        loop For each entity
            H->>L: beforeQuery(singleStatement)
            H->>DB: INSERT ... RETURNING id
            L->>L: Capture individual statement
        end
    end
    
    L->>T: Batch metrics available
```

### 3. Batch Capture Mechanism

The workshop includes a sophisticated observability layer:

```kotlin
// Datasource Proxy intercepts all SQL operations
@Configuration
class DsProxyListeners {
    @Bean
    @Primary
    fun dataSource(actualDataSource: DataSource): DataSource {
        return ProxyDataSourceBuilder.create(actualDataSource)
            .listener(CaptureBatchListener())
            .build()
    }
}
```

## 🎯 Component Responsibilities

### Core Entities

| Component | Responsibility | Key Feature |
|-----------|----------------|-------------|
| `UserIdentity` | Demonstrates IDENTITY limitations | `@GeneratedValue(IDENTITY)` prevents batching |
| `UserSequence` | Shows optimal batching | `@SequenceGenerator(allocationSize=50)` enables batching |
| `UserAssigned` | Manual ID control | Application-managed IDs allow full batching |

### Testing Infrastructure

| Component | Purpose | Implementation |
|-----------|---------|----------------|
| `BaseBatchTest` | Common test configuration | Testcontainers + Hibernate settings |
| `BatchCapture` | Metrics collection | Thread-safe batch size tracking |
| `CaptureBatchListener` | SQL interception | Real-time batch detection |
| `SqlOp` | Operation classification | INSERT/UPDATE/DELETE categorization |

## 🔧 Configuration Layer Architecture

### Spring Boot Configuration Hierarchy

```yaml
# 1. Base Configuration (application.yml)
spring:
  jpa:
    properties:
      hibernate.jdbc.batch_size: 25

# 2. Test Configuration (BaseBatchTest.kt)
@DynamicPropertySource
fun props(reg: DynamicPropertyRegistry) {
    reg.add("spring.jpa.properties.hibernate.jdbc.batch_size") { "25" }
    reg.add("spring.jpa.properties.hibernate.order_inserts") { "true" }
}

# 3. Database-specific Configuration
reg.add("spring.datasource.url") { 
    postgres.jdbcUrl + "?reWriteBatchedInserts=true" 
}
```

### Batching Decision Tree

```mermaid
flowchart TD
    A[Entity Operation] --> B{ID Strategy?}
    
    B -->|IDENTITY| C[Individual INSERTs]
    B -->|SEQUENCE| D{Batch Size Configured?}
    B -->|ASSIGNED| D
    
    D -->|No| C
    D -->|Yes| E{Same Entity Type?}
    
    E -->|No| F[Mixed Batch<br/>Limited Grouping]
    E -->|Yes| G{order_inserts=true?}
    
    G -->|No| F
    G -->|Yes| H[Optimal Batching<br/>Max Efficiency]
    
    C --> I[❌ No Batching Benefit]
    F --> J[⚠️ Partial Batching]
    H --> K[✅ Full Batching]
    
    style C fill:#ffcccc
    style F fill:#ffffcc
    style H fill:#ccffcc
```

## 🔍 Monitoring & Observability Architecture

### 1. Multi-Layer Monitoring

```kotlin
// Layer 1: Hibernate Statistics (Built-in)
sessionFactory.statistics.entityInsertCount

// Layer 2: Datasource Proxy (Custom)
QueryExecutionListener.afterQuery(execInfo, queries)

// Layer 3: Application Metrics (Custom)
BatchCapture.insertBatches.add(batchSize)
```

### 2. Batch Detection Logic

```kotlin
class CaptureBatchListener : QueryExecutionListener {
    override fun afterQuery(execInfo: ExecutionInfo, queries: MutableList<QueryInfo>) {
        when {
            // True JDBC batching
            execInfo.isBatch -> {
                BatchCapture.insertBatches += execInfo.batchSize
            }
            
            // Driver-rewritten multi-row INSERTs
            isMultiRowInsert(queries.first().query) -> {
                val rowCount = countValueGroups(sql)
                BatchCapture.multiRowInsertGroups += rowCount
            }
            
            // Individual statements (no batching)
            else -> {
                // Recorded but not as batches
            }
        }
    }
}
```

## 🎪 Testing Strategy Architecture

### 1. Test Class Hierarchy

```kotlin
abstract class BaseBatchTest {
    // Common: Testcontainers, configuration, setup
}

class UserSequenceBatchTest : BaseBatchTest() {
    // Specific: SEQUENCE strategy tests
}

class UserIdentityBatchTest : BaseBatchTest() {
    // Specific: IDENTITY strategy tests  
}

class UserAssignedBatchTest : BaseBatchTest() {
    // Specific: Manual ID tests
}
```

### 2. Test Execution Flow

```mermaid
graph LR
    A[Test Start] --> B[Reset BatchCapture]
    B --> C[Execute Repository Operation]
    C --> D[SQL Intercepted by Proxy]
    D --> E[Batch Metrics Captured]
    E --> F[Assert Expected Batching]
    F --> G[Test Complete]
    
    style A fill:#e1f5fe
    style G fill:#c8e6c9
```

## 🚀 Performance Characteristics

### Batching Effectiveness by Strategy

| Strategy | Insert Performance | Update Performance | Memory Usage | ID Predictability |
|----------|-------------------|-------------------|--------------|-------------------|
| **IDENTITY** | ❌ Poor (N queries) | ✅ Good (batched) | ✅ Low | ✅ Sequential |
| **SEQUENCE** | ✅ Excellent (batched) | ✅ Good (batched) | ⚠️ Medium | ⚠️ Gaps possible |
| **ASSIGNED** | ✅ Excellent (batched) | ✅ Good (batched) | ✅ Low | ✅ Full control |

### Scaling Characteristics

```kotlin
// Performance scaling with entity count
// IDENTITY: O(n) - linear with entity count
// SEQUENCE: O(n/batch_size) - scales with batch efficiency  
// ASSIGNED: O(n/batch_size) - optimal scaling

fun estimateOperations(entityCount: Int, batchSize: Int, strategy: IdStrategy): Int {
    return when (strategy) {
        IDENTITY -> entityCount  // One query per entity
        SEQUENCE -> ceil(entityCount.toDouble() / batchSize).toInt()  // Batched
        ASSIGNED -> ceil(entityCount.toDouble() / batchSize).toInt()  // Batched
    }
}
```

## 🔐 Security & Best Practices

### Connection Security
- **Connection Pooling**: HikariCP with proper sizing
- **Prepared Statements**: Automatic SQL injection protection
- **Transaction Isolation**: Configured for consistency

### Resource Management
- **Memory Bounds**: Batch size limits prevent OOM
- **Connection Limits**: Pool sizing prevents connection exhaustion  
- **Transaction Scope**: Proper boundaries prevent lock contention

This architecture provides a complete learning environment for understanding Hibernate batching while maintaining production-ready patterns and practices.