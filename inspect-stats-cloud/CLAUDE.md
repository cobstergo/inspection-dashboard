# 巡检项统计运营系统 - 云端 Java 后端

## 项目概述
基于设计文档（设计文档.md）中的云端子系统设计，构建 Java Spring Boot 云端后端服务。

## 技术栈
- Java 17+
- Spring Boot 3.x
- MyBatis
- SQLite3
- Maven
- 无中间件缓存（进程内 TTLLRUCache，不依赖 Redis）
- MyBatis 3.x（SQL 映射框架，标准 SQL 兼容双数据库）
- SQLite3（本地开发，零配置，默认）
- PostgreSQL 12+（测试/生产环境，通过 Spring Profile 切换）

## 项目结构
```
inspect-stats-cloud/
├── pom.xml
├── src/main/java/com/inspectstats/
│   ├── InspectStatsApplication.java
│   ├── config/
│   │   └── CacheConfig.java
│   ├── controller/
│   │   ├── InspectReportController.java
│   │   └── StatsController.java
│   ├── service/
│   │   ├── InspectReportService.java
│   │   ├── StatsService.java
│   │   └── impl/
│   ├── mapper/
│   │   ├── InspectGenerationRecordMapper.java
│   │   ├── ClientMapper.java
│   │   └── InspectTypeMapper.java
│   ├── entity/
│   │   ├── InspectGenerationRecord.java
│   │   ├── Client.java
│   │   └── InspectType.java
│   ├── dto/
│   │   ├── ReportRequest.java
│   │   ├── StatsSummaryResponse.java
│   │   └── ...
│   ├── cache/
│   │   ├── TTLLRUCache.java
│   │   ├── RateLimiter.java
│   │   ├── IdempotencyCache.java
│   │   └── TypeDictCache.java

│   ├── exception/
│   │   ├── GlobalExceptionHandler.java
│   │   └── BusinessException.java
│   └── common/
│       ├── ApiResponse.java
│       └── PageResult.java
├── src/main/resources/
│   ├── application.yml
│   └── schema.sql
└── src/test/java/com/inspectstats/
    └── ...
```

## 数据库切换

```bash
# 默认：SQLite（本地开发）
java -jar inspect-stats-cloud.jar

# PostgreSQL（测试/生产）
java -jar inspect-stats-cloud.jar --spring.profiles.active=postgres

# 或设置环境变量
SPRING_PROFILES_ACTIVE=postgres
PGHOST=db.example.com PGPORT=5432 PGDATABASE=inspect_stats PGUSER=app PGPASSWORD=secret
```

## 关键约束
1. **必须兼容设计文档中的所有 API 接口和数据结构**
2. **进程内缓存**：不依赖 Redis，自己实现 TTLLRUCache（参考设计文档第10章）
3. **幂等设计**：基于 X-Request-ID 的去重
4. **无需鉴权**：接口开放访问，通过 IP 限流
5. **API 版本化**：URL 路径 /api/v1/
6. **统一响应格式**：{code, message, data}
