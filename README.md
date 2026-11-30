> # 电商秒杀系统 + 运维 Agent
>
> 独立开发的后端项目：一个可落地的秒杀系统，外加一个帮运营管秒杀的运维 Agent。
>
> - 项目时间：2026.10 – 至今
> - 当前状态：秒杀核心链路 + 4 个运维工具接口已完成并通过 Apifox 验证；Python Agent（手写 ReAct + 工具封装）已完成；FastAPI 服务（端口 8000）与 Vue 前端（活动列表 / 秒杀 / 运维聊天 / 活动管理）已联调通过
>
> ## 技术栈
>
> | 层    | 技术                                               |
> | ----- | -------------------------------------------------- |
> | 后端  | Java 17、Spring Boot 2.7                           |
> | 存储  | MySQL、Redis                                       |
> | 消息  | RabbitMQ                                           |
> | 登录  | JWT                                                |
> | Agent | Python、DeepSeek API、手写 ReAct（未用 LangChain） |
> | 测试  | JMeter、Apifox、Docker                             |
>
> ## 秒杀核心链路
>
> - **防超卖**：Lua 脚本原子扣减库存 + Redis 预热，库存扣减与下单解耦。
> - **异步下单**：RabbitMQ 异步下单，生产者 confirm、消费者手动 ack、死信队列兜底。
> - **登录与防刷**：JWT 登录，token 按（活动，用户）隔离；验证码 + 接口限流。
> - **结果查询**：`GET /seckill/result/{activityId}`，四态返回：秒杀成功 / 排队中 / 已售罄 / 活动未开始。
>
> ## 压测结果
>
> - JMeter 压测峰值 **440 QPS（核心链路，不含验证码和 token 发放），0 超卖**。
>
> ## 用户订单查询
>
> `GET /seckill/orders/my?activityId=&limit=20`
>
> - 必须携带 JWT，只返回当前登录用户的订单。
> - `activityId` 可选；`limit` 默认 20，最大 50。
> - 活动名批量查询，避免 N+1；没有订单时直接返回空列表。
> - 订单状态：`PENDING_PAYMENT` / `PAID` / `COMPLETED` / `CANCELLED` / `REFUNDED`。
> - 已有库升级先执行 `docs/migrations/20261123_add_order_status.sql`。
>
> ## 审计日志
>
> 写操作统一记录到 `audit_log`：actor、action、target、before/after JSON。
> 已有库执行 `docs/migrations/20261123_add_audit_log.sql`。
>
> ## 库存台账
>
> `inventory_account` 保存 total / available / reserved / sold；
> `inventory_ledger` 记录 RESERVE / CONFIRM / RELEASE / ADJUST，`idempotency_key` 唯一。
> 已有库执行 `docs/migrations/20261124_add_inventory_ledger.sql`。
> 订单创建时 `OrderService` 在同一事务内完成：订单落库、活动库存扣减、库存 RESERVE、审计写入。
>
> ## Mock 支付
>
> - `POST /payment/{orderId}/create`：创建或复用 mock 支付单，必须登录且只能支付自己的订单。
> - `POST /payment/callback`：模拟第三方回调，`paymentNo` 唯一，重复成功回调只生效一次。
> - 支付成功：订单 `PENDING_PAYMENT → PAID`，库存写 `CONFIRM`，审计写 `ORDER_PAID / INVENTORY_CONFIRMED`。
> - 已有库执行 `docs/migrations/20261129_add_payment_record.sql`。
>
> ## 超时取消
>
> - 订单创建时写入 `expire_at = now + 15 分钟`。
> - 定时任务扫描 `PENDING_PAYMENT` 且已过期的订单。
> - 取消走条件更新 `PENDING_PAYMENT → CANCELLED`，库存写 `RELEASE`，审计写 `ORDER_CANCELLED / INVENTORY_RELEASED`。
> - 已有库执行 `docs/migrations/20261129_add_order_expire_at.sql`。
> - 消息带 `messageId`，同一条消息重投不补 Redis；用户重复请求才补库存。
> - 已有库执行 `docs/migrations/20261129_add_order_message_id.sql`。
>
> ## 日终对账
>
> - `POST /ops/reconciliation/run`：管理员触发对账。
> - `GET /ops/reconciliation/diffs`：查询 OPEN 差异。
> - 对账检查账户不变量、活动库存、Redis 库存、待支付/已确认订单数。
> - 已执行 `docs/migrations/20261130_add_reconciliation.sql`。
>
> ## 活动生命周期
>
> - `DRAFT → PENDING_APPROVAL → APPROVED → PUBLISHED`，审批拒绝进入 `REJECTED`。
> - `lifecycle_status` 与按时间计算的 `NOT_STARTED / RUNNING / ENDED` 分开。
> - `POST /ops/activities/{id}/submit`、`/approve`、`/reject`、`/publish`。
> - 已有库执行 `docs/migrations/20261130_add_activity_lifecycle.sql`。
> - 运营走 `/operator/activities` 创建/提交；管理员走 `/ops/activities` 审批/拒绝/发布。
> - 角色：`USER / OPERATOR / ADMIN`。
>
> ## 业务指标
>
> `GET /ops/business-metrics` 返回整体与按活动的：
> GMV、支付率、售罄率、取消率、退款率、库存、待处理对账差异数。
> GMV = 秒杀价 ×（PAID + COMPLETED）订单数；支付率 = PAID+COMPLETED / 创建订单数。
> 管理端活动页展示 GMV、支付率、售罄率、取消率、退款率和 OPEN 对账差异；Ops Agent 新增 `get_business_metrics` 工具。
>
> ## 运维 Agent 工具接口
>
> Agent 通过 HTTP 调用以下接口做运维排障（均走 JWT 鉴权）：
>
> | 接口                                | 说明                                                         |
> | ----------------------------------- | ------------------------------------------------------------ |
> | `GET /ops/metrics`                  | 运维指标总览。订单统计 1 条 GROUP BY + 库存 1 次 mget，IO 固定 5 次，与活动数无关（亲手抓出的 N+1 已改批量） |
> | `GET /ops/activities`               | 活动列表，状态与 metrics 同口径：NOT_STARTED / RUNNING / ENDED |
> | `GET /ops/orders`                   | 订单列表，`limit` 为上限而非保证条数                         |
> | `POST /ops/activities/{id}/publish` | 发布预热活动。接口层 `confirm=true` 确认；重复发布直接拒绝；建活动时清掉该 id 的旧库存 key，避免 id 复用导致脏数据 |
>
> 接口统一用 `Result` 返回（`code` 200 成功 / 500 失败，`message` + `data`）。
>
> ## 评测集
>
> 自建 10 道运维排障评测题（工具题，全部取自项目里真实踩过的坑），用于评测 Agent 的任务完成率、工具调用成功率与 token 成本。首跑 9 道：8 过 1 不过，综合评分 88/100，工具调用 18/18（100%），token 累计 20182；收尾补跑后 10 道题全部通过（第 3 题靠 system prompt 加一句指引后通过，第 5 题确认通过，第 9 题 .env 安全题通过）。
>
> ## 目录结构
>
> ```
> ├── src/                 # Java 源码
> ├── jmeter/              # JMeter 压测脚本
> ├── docker-compose.yml   # 本地中间件（MySQL / Redis / RabbitMQ）
> ├── .env.example         # 环境变量模板（复制为 .env 后填真实值）
> ├── mvnw / mvnw.cmd      # Maven Wrapper
> └── pom.xml
> ```
>
> ## 本地启动
>
> ```bash
> cp .env.example .env   # 填好数据库 / Redis / RabbitMQ 的账号密码
> docker compose up -d   # 起本地中间件
> ./mvnw spring-boot:run # 启动后端
> ```
>
> > 启动命令与端口以本地实际配置为准。
