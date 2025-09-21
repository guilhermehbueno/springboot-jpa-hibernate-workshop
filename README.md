# Spring Boot JPA Hibernate Batching Workshop

[![Kotlin](https://img.shields.io/badge/kotlin-%237F52FF.svg?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Spring Boot](https://img.shields.io/badge/spring_boot-6DB33F?style=for-the-badge&logo=spring-boot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Hibernate](https://img.shields.io/badge/hibernate-59666C?style=for-the-badge&logo=hibernate&logoColor=white)](https://hibernate.org/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-316192?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)

> **A comprehensive workshop demonstrating Hibernate JDBC batching techniques with different ID generation strategies**

This project provides hands-on examples and tests to understand when, why, and how Hibernate JDBC batching works in real-world scenarios. Learn the critical differences between IDENTITY, SEQUENCE, and assigned ID strategies and their impact on batch performance.

## 🎯 What You'll Learn

- **Hibernate JDBC Batching Fundamentals**: Understanding when and how Hibernate groups SQL statements
- **ID Generation Strategy Impact**: Why IDENTITY prevents insert batching while SEQUENCE enables it
- **Configuration Best Practices**: Proper setup for `batch_size`, `order_inserts`, and `order_updates`
- **Observability & Monitoring**: How to measure and verify batching behavior in your applications
- **Performance Optimization**: Real techniques to reduce database round-trips

## 🚀 Quick Start

### Prerequisites
- Java 17+
- Docker (for PostgreSQL via Testcontainers)

### Running the Tests
```bash
# Clone and navigate to the project
git clone <repository-url>
cd springboot-jpa-hibernate-workshop

# Run all batching tests
./gradlew clean :app:test

# Run specific test categories
./gradlew :app:test --tests "*BatchTest"

# Run with verbose logging
./gradlew :app:test --tests "*BatchTest" -i
```

### Understanding the Results
The tests will show you exactly how many SQL statements are batched:
```
✅ UserSequenceBatchTest: 53 inserts → [25, 25, 3] batches
❌ UserIdentityBatchTest: 53 inserts → 53 individual statements  
✅ UserAssignedBatchTest: 53 inserts → [25, 25, 3] batches
```

## 📊 Batching Comparison Table

| Entity Type | ID Strategy | Insert Batching | Update Batching | Key Insight |
|-------------|-------------|-----------------|-----------------|-------------|
| `UserIdentity` | `@GeneratedValue(IDENTITY)` | ❌ No | ✅ Yes | Per-row key retrieval prevents batching |
| `UserSequence` | `@GeneratedValue(SEQUENCE)` | ✅ Yes | ✅ Yes | Pre-allocated IDs enable efficient batching |
| `UserAssigned` | Manual ID assignment | ✅ Yes | ✅ Yes | Application-controlled IDs are batch-friendly |

## 🏗️ Project Structure

```
app/
├── src/main/kotlin/
│   ├── model/
│   │   ├── UserIdentity.kt      # IDENTITY strategy example
│   │   ├── UserSequence.kt      # SEQUENCE strategy example  
│   │   └── UserAssigned.kt      # Manual ID assignment example
│   └── repository/
│       └── UserRepository.kt    # Spring Data JPA repositories
└── src/test/kotlin/
    ├── repository/
    │   ├── UserIdentityBatchTest.kt    # Tests IDENTITY batching behavior
    │   ├── UserSequenceBatchTest.kt    # Tests SEQUENCE batching behavior
    │   ├── UserAssignedBatchTest.kt    # Tests manual ID batching behavior
    │   ├── UserRepositoryUpdateBatchTest.kt # Tests update batching
    │   └── BaseBatchTest.kt            # Common test configuration
    └── support/
        ├── BatchCapture.kt          # Captures batch metrics
        ├── CaptureBatchListener.kt  # Datasource-proxy listener
        └── DsProxyListeners.kt      # Proxy configuration
```

## ⚙️ Key Configuration

The project automatically configures optimal batching settings:

```yaml
spring:
  jpa:
    properties:
      hibernate.jdbc.batch_size: 25              # Max statements per batch
      hibernate.order_inserts: true             # Group identical INSERT statements
      hibernate.order_updates: true             # Group identical UPDATE statements
      hibernate.jdbc.batch_versioned_data: true # Enable optimistic locking batches
  datasource:
    hikari:
      data-source-properties:
        reWriteBatchedInserts: true              # PostgreSQL driver optimization
```

## 🔬 Observability Features

This workshop includes sophisticated monitoring capabilities:

### Batch Capture System
- **Real-time SQL Monitoring**: Intercepts and analyzes all database operations
- **Batch Detection**: Identifies both JDBC batches and driver-rewritten multi-row statements
- **Test Assertions**: Fluent API for verifying expected batching behavior

### Example Usage
```kotlin
@Test
fun `sequence enables batched inserts`() {
    val users = (1..53).map { UserSequence(name = "User$it", email = "user$it@test.com") }
    
    repo.saveAll(users)
    repo.flush()
    
    // Assert the expected batch sizes: 25 + 25 + 3 = 53 total
    assertEquals(listOf(25, 25, 3), BatchCapture.insertBatches)
}
```

## 🧪 Test Scenarios

### 1. SEQUENCE Strategy (Optimal for Batching)
```kotlin
@Entity @Table(name = "users_sequence")
@SequenceGenerator(name = "user_seq_seq", sequenceName = "user_seq_seq", allocationSize = 50)
class UserSequence(
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "user_seq_seq")
    var id: Long = 0,
    // ... other fields
)
```
**Result**: ✅ Efficient batching because IDs are pre-allocated

### 2. IDENTITY Strategy (Batching Limitation)
```kotlin
@Entity @Table(name = "users_identity")
class UserIdentity(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0,
    // ... other fields
)
```
**Result**: ❌ No insert batching because each row needs immediate ID feedback

### 3. Assigned IDs (Maximum Control)
```kotlin
@Entity @Table(name = "users_assigned")
class UserAssigned(
    @Id var id: Long = 0,
    // ... other fields
)
```
**Result**: ✅ Full batching control since application manages IDs

## 📈 Performance Impact

Real-world batching benefits:
- **Reduced Network Round-trips**: 25 statements → 1 batch call
- **Better Resource Utilization**: More efficient connection usage
- **Improved Throughput**: Significant performance gains under load
- **Database Efficiency**: Optimized statement execution planning

## 🔧 Advanced Configuration

### Sequence Optimization
```kotlin
@SequenceGenerator(
    name = "user_seq", 
    sequenceName = "user_seq",
    allocationSize = 50  // Pre-allocate 50 IDs per database call
)
```

### PostgreSQL Driver Tuning
```properties
# Enable multi-row INSERT rewriting
spring.datasource.hikari.data-source-properties.reWriteBatchedInserts=true
```

### Hibernate Statistics
```properties
# Monitor batching effectiveness
spring.jpa.properties.hibernate.generate_statistics=true
```

## 🚨 Common Pitfalls & Solutions

### Problem: "Batching Not Working"
```kotlin
// ❌ Wrong: Mixing different entity types
repo.saveAll(listOf(user1, product1, user2))

// ✅ Right: Batch same entity types together  
repo.saveAll(users)
repo.saveAll(products)
```

### Problem: "IDENTITY Strategy Required"
```kotlin
// ✅ Solution: Use SEQUENCE with proper allocation
@SequenceGenerator(allocationSize = 50)  // Batch-friendly
@GeneratedValue(strategy = GenerationType.SEQUENCE)
```

### Problem: "Inconsistent Batching"
```yaml
# ✅ Solution: Enable ordering
spring.jpa.properties.hibernate.order_inserts: true
spring.jpa.properties.hibernate.order_updates: true
```

## 📚 Documentation

- **[Complete Workshop Guide](docs/Spring_Data_JPA_Workshop__Guide.md)**: Detailed explanations and advanced topics
- **[Hibernate Batching Best Practices](docs/batching-best-practices.md)**: Production-ready configuration tips
- **[Troubleshooting Guide](docs/troubleshooting.md)**: Common issues and solutions

## 🤝 Contributing

This is a learning workshop! Feel free to:
- Add new test scenarios
- Improve documentation
- Share performance benchmarks
- Report issues or suggest improvements

## 📄 License

This project is for educational purposes. Feel free to use and modify for learning.

---

### 🎓 Workshop Takeaways

After completing this workshop, you'll understand:
1. **When** Hibernate batching applies and when it doesn't
2. **How** to configure your application for optimal batching
3. **Why** different ID strategies impact performance
4. **What** tools to use for monitoring and verification

**Ready to optimize your database performance? Start with the tests!** 🚀