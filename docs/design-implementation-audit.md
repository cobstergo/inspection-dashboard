# ShopHub 设计与实现一致性审查报告

**项目**: D:\HW-ICT-CMP-04-main  
**审查日期**: 2026-06-30  
**审查范围**: design-docs/ (19份) vs code/ (478个Java文件)  
**结论**: 12项不一致，其中P0级4项、P1级2项、P2级2项、P3级4项

---

## 一、通过项

| 检查项 | 结果 |
|--------|------|
| ORM技术栈 (Spring Data JPA/Hibernate) | 全部43个实体使用@Entity/@Table，Repository继承JpaRepository |
| API端点URL (66个) | 全部匹配附录A，HTTP Method一致 |
| 技术栈版本 (Java 17, Spring Boot 3.2.x, Maven) | 一致 |
| 缓存技术 (Spring Cache + Caffeine) | 已配置 |
| 事件基类 (ApplicationEvent) | 继承AbstractDomainEvent |
| 统一错误响应 (code/message/traceId/details) | 符合 |
| application.yml配置 | 与附录B一致 |
| 关键接口方法签名 | 匹配 |

---

## 二、严重不一致 (P0)

### P0-1: 购物车存储方式违背设计

**设计**: `01-项目概述.md` S5.2: "购物车是临时数据，存储在 Caffeine 本地缓存中，TTL 为 7 天"
**设计**: `02-系统架构.md` S7: "购物车不得落库保存临时明细"
**实现**: CartService 使用 CartRepository/CartItemRepository (JPA) 持久化到H2数据库。CartCacheManager 是死代码。

**文件**: `code/ecommerce-cart/src/main/java/com/ecommerce/cart/service/CartService.java`

---

### P0-2: 支付回调未验证X-Payment-Signature签名

**设计**: `02-系统架构.md` S8.4: "支付回调接口使用本地模拟签名头 X-Payment-Signature"
**实现**: PaymentCallbackService 有signature字段但只记录日志，从未验证。

**文件**:
- `code/ecommerce-payment/.../service/PaymentCallbackService.java`
- `code/ecommerce-payment/.../dto/PaymentCallbackRequest.java`

---

### P0-3: 评价不校验购买记录

**设计**: `13-评价服务设计.md` S2: "评价服务必须调用订单服务验证购买记录，不得允许未购买用户评价"
**实现**: ReviewService.createReview() 完全不调用订单服务。

**文件**: `code/ecommerce-review/.../service/ReviewService.java`

---

### P0-4: 事件类跨模块重复定义且字段不兼容

**OrderPaidEvent** — order模块有 `paidAmount`，loyalty模块有 `payableAmount`（不同字段！）
**ReviewApprovedEvent** — review模块和loyalty模块各有一份

Spring ApplicationEvent按Class类型派发，loyalty自己定义的事件类永远收不到发布方的事件。

**文件**:
- `code/ecommerce-order/.../event/OrderPaidEvent.java`
- `code/ecommerce-loyalty/.../event/OrderPaidEvent.java` (应删除)
- `code/ecommerce-review/.../event/ReviewApprovedEvent.java`
- `code/ecommerce-loyalty/.../event/ReviewApprovedEvent.java` (应删除)

---

## 三、中等不一致 (P1)

### P1-1: AddressFormatter参数顺序错误

**设计**: `format(String province, String city, String district, String detail)`
**实现**: `format(String city, String province, String district, String detail)` — city和province顺序颠倒

**文件**: `code/ecommerce-user/.../service/AddressFormatter.java`

---

### P1-2: NotificationRequest缺少variables字段

**设计**: 字段含 `variables`（模板变量Map）
**实现**: 无 `variables`，替换为 `subject` 和 `content`

**文件**: `code/ecommerce-common/.../notification/NotificationRequest.java`

---

## 四、轻微不一致 (P2/P3)

### P2-1: LogisticsCommandService接口缺失
**设计**: `02-系统架构.md` S4 列出此接口
**实现**: 代码库中不存在

### P2-2: 注册流程绕过邮箱激活
**设计**: 注册 -> PENDING_ACTIVATION -> 激活邮件 -> ACTIVE
**实现**: register() 直接将状态设为 ACTIVE

**文件**: `code/ecommerce-user/.../service/UserRegisterService.java`

### P3-1: 设计事件未实现
UserRegisteredEvent、ShipmentDeliveredEvent 未找到

### P3-2: 代码有设计未定义事件
PaymentFailedEvent、OrderCancelledEvent

### P3-3: StockReservation表名单复数差异
设计STOCK_RESERVATIONS vs 代码stock_reservation

### P3-4: 管理端点未登记
4个额外端点未在附录A登记（含reset-sandbox/bootstrap-admin可能违反测试隔离规定）
