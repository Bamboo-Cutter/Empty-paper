# Empty Paper · 空纸

首版面向澳洲本地二手交易，优先 iPhone。客户端采用 Vue 3、TypeScript、Pinia、Vue Router 与 Capacitor，后端采用 Java 17、Spring Boot 3 和 PostgreSQL 16。当前可在开发环境用两个账户验证从发帖到私信议价、标记售出和下架的流程。

**[手机端启动与验收指南](MOBILE.md)** · [数据库 ER 图](backend/docs/ERD.md) · [iOS 工程](mobile/ios/App) · [后端接口](backend/src/main/java/com/emptypaper)

下方保留原始规划供团队参考。独立桌面网站、线上支付、订单、管理后台与发布流程尚未交付，当前范围以启动指南为准。

---

<img width="1158" height="737" alt="image" src="https://github.com/user-attachments/assets/fdced884-da75-4d10-b367-09a982562d9f" />


# 1) 技术选型（务实可交付）

* 前端 Web：**Vue 3 + Vite + TypeScript + Pinia + Vue Router**
  UI：Naive UI / Element Plus（二选一），图标 lucide/vue。
* iOS 客户端：**Capacitor + Vue 同仓复用**（一个 Vue 代码基座 = Web + iOS 双端），如需原生能力（相机/文件/推送）用 Capacitor 插件。
* 后端：**Spring Boot 3 (Java 17)**（生态成熟、开发效率最高）

  * Web 层：Spring MVC + Spring Security + JWT
  * 数据：**PostgreSQL**（交易/检索稳定可靠）
  * 对象存储：**S3 兼容（如 Cloudflare R2 / AWS S3）** 用于图片
  * 搜索：**OpenSearch/Elasticsearch（可到第 2 里程碑再接）**；前期用 Postgres + trigram/GIN 索引先顶住
  * 缓存：Redis（会话黑名单、热门列表缓存）
  * 消息与实时：WebSocket（Spring Messaging）或 SSE；队列用简单化 **Spring for RabbitMQ**（可到支付通知再接）
* 支付与合规：**Stripe（AU 支持，后续可接 Apple Pay）**，先做“担保支付 / 平台抽佣”基础流。
* 图片处理：前端裁剪 + 后端简单压缩（imgproxy/Thumbor 可选，或直接 S3 转码）。
* 部署：

  * 后端：Docker 容器（**Fly.io / Render / Railway / AWS** 择一），**Postgres 托管实例**
  * 前端 Web：**Vercel/Netlify/Cloudflare Pages**
  * 静态图：S3 + CDN（Cloudflare）
  * 域名与 HTTPS：Cloudflare 管理
* 监控：Sentry（前后端）、UptimeRobot、简单访问与错误日志（JSON）。
* 文档：OpenAPI（springdoc-openapi），Swagger-UI 自动发布。

# 2) MVP 范围（8 周必须上线的）

**用户视角**

* 注册/登录（邮箱 + Apple/Google；短信可延后）、个人资料与评分
* 发布与管理商品（标题、描述、分类、价格、图片、位置/区域）
* 搜索与筛选（关键词、分类、价格区间、距离/区域、成色）
* 聊天（买家卖家 IM），可发图（限大小）
* 下单与担保支付（Stripe），订单状态流转（待支付→已支付→面交/寄送→完成/申诉）
* 评价与举报（安全基线）
* 通知（站内、可选推送）

**平台视角**

* 审核（手动/半自动词表）、封禁、类目管理
* 基础风控（敏感词、重复发帖限流、频率限制）

# 3) 领域模型（核心表）

* `user`（id, email, name, avatar, role, rating_avg, rating_cnt, created_at）
* `item`（id, seller_id FK, title, description, category_id, price, currency, condition, status[draft|active|sold|removed], location_suburb, lat, lon, created_at）
* `item_image`（id, item_id FK, url, order_idx）
* `category`（id, name, parent_id）
* `chat_thread`（id, buyer_id, seller_id, item_id, last_msg_at）
* `chat_message`（id, thread_id, sender_id, type[text|image], content/url, created_at, read）
* `order`（id, buyer_id, seller_id, item_id, amount, currency, status[created|paid|delivering|completed|canceled|disputed], created_at）
* `payment`（id, order_id, provider[stripe], intent_id, status, amount）
* `review`（id, order_id, reviewer_id, reviewee_id, stars, comment, created_at）
* `report`（id, reporter_id, target_type[item|user], target_id, reason, status）
* 审计与风控表（login_attempt, moderation_log 等）后补

# 4) API 粗粒度设计（示例）

* 认证：`POST /api/auth/register` `POST /api/auth/login` `POST /api/auth/oauth/{provider}` `POST /api/auth/refresh`
* 用户：`GET /api/me` `PUT /api/me` `GET /api/users/{id}`
* 商品：`POST /api/items` `GET /api/items?kw=&cat=&min=&max=&suburb=` `GET /api/items/{id}` `PUT /api/items/{id}` `DELETE /api/items/{id}`
* 图片直传：`POST /api/uploads/presign`（S3 直传）
* 聊天：`GET /api/threads` `POST /api/threads` `GET /api/threads/{id}/messages` `POST /api/threads/{id}/messages`
* 订单/支付：`POST /api/orders` `GET /api/orders/{id}` `POST /api/orders/{id}/pay` `POST /api/payments/webhook`
* 评价/举报：`POST /api/reviews` `POST /api/reports`
* 管理：`GET /api/admin/items` `POST /api/admin/items/{id}/moderate`

# 5) 架构草图

* **SPA（Vue）** 调 **REST + WebSocket**
* **Spring Boot** 提供业务与鉴权（JWT Bearer）；Redis 缓存；Postgres 持久化；S3 图片；Stripe 支付
* **CDN** 为前端与图片加速；**队列**在支付/通知阶段介入

# 6) 非功能目标（可量化）

* 可用性：>99%（单区），P95 API < 300ms（读）、< 700ms（写/支付）
* 安全：OWASP Top 10 基线；JWT 15min + Refresh；图片白名单 MIME；限流（登录/发帖/搜索）
* 隐私：最小化采集；GDPR/澳隐私法基本对齐；日志去敏
* 可观测性：错误告警 < 5 分钟触达；慢查询日志开启

# 7) 8 周里程碑 & 每周交付

**周 1 – 立项与底座**

* 仓库与分支策略（main/prod, dev, feature/*）；Commit 约定（Conventional Commits）
* 前端脚手架（Vite + Vue + Pinia + Router + UI），鉴权壳就绪
* 后端脚手架（Spring Boot 3, Security, JPA, Flyway, Testcontainers）
* Postgres/Redis/S3/Stripe 沙盒接通；OpenAPI 基线
* **演示**：注册/登录→发 Hello API；前端路由与状态管理跑通

**周 2 – 商品与图片**

* Item/Category CRUD，S3 直传 & 前端多图上传
* 列表/详情/搜索（先 DB 索引），分页与排序
* 审核与下架后台最小版
* **演示**：发布商品→前台展示→后台可下架

**周 3 – 聊天与通知**

* Thread/Message 实时（WS/SSE），图片消息
* 已读未读、消息列表、商品页一键发起对话
* 站内通知（订单与消息触达）
* **演示**：买卖双方实时聊天

**周 4 – 订单与支付（担保）**

* 下单→支付意图→回调（Webhook）→订单状态机
* 平台抽佣/服务费字段预留；取消与超时关闭
* **演示**：完整支付沙盒流转（创建→支付→完成/取消）

**周 5 – 评价与举报 + 搜索强化**

* 交易完成后评价（影响用户评分）
* 举报与后台处理流
* 搜索增强（相似度/标签/分词；必要时接 OpenSearch）
* **演示**：评价体系与举报闭环

**周 6 – 安全加固与风控**

* 限流（登录/发帖/举报/搜索）、敏感词校验、图片内容校验策略
* 审计日志、管理后台细化（封禁、节流参数）
* **演示**：风控阈值开关，审计可查

**周 7 – 打磨与压测**

* 前端细节（空态、骨架屏、错误提示、可达性）
* P95 性能与慢查询治理、缓存与索引复查
* Sentry 告警、备份策略、灾备演练
* **演示**：性能对比报告 & 闭环缺陷清单

**周 8 – 上线与移交**

* 域名/HTTPS/CDN；CI/CD 完整流水线
* 管理员手册、系统架构与运维文档、API 文档
* **演示**：生产环境可访问的最小可用版本（Web + iOS TestFlight）

# 8) Jira 结构（直接照此建）

**项目模板**：Scrum（2 周 Sprint × 4）
**Epic（建议）**

1. Auth & User
2. Listing & Media
3. Search & Discovery
4. Chat & Notification
5. Order & Payment
6. Review & Report
7. Admin & Moderation
8. Security & Observability
9. DevOps & Release

**Issue 类型**：Epic / Story / Task / Bug / Spike
**工作流**：To Do → In Progress → In Review → QA → Done
**Swimlanes**：按 Epic；**Components**：frontend-web / ios / backend / devops / secops
**Labels**：perf, a11y, p0/p1, legal, payment, moderation
**Versions / Releases**：v0.1-alpha（周4），v0.2-beta（周6），v1.0（周8）

**Definition of Ready (DoR)**

* 明确验收标准（Given/When/Then）
* 设计/接口/错误态已评审
* 数据与权限说明清晰
  **Definition of Done (DoD)**
* 通过代码评审 + 单元/集成测试
* Swagger 已更新；前端类型已对齐
* 日志/告警覆盖；已部署到环境；用户路径可演示

# 9) CI/CD 与环境

* GitHub Actions：

  * 前端：lint → build → preview 部署（dev），tag → 生产部署
  * 后端：unit + integration（Testcontainers）→ 构建 Docker → 推镜像 → 部署
* 环境分层：dev / staging / prod（独立 DB、S3 前缀）
* 密钥管理：GitHub Environments + Cloud Provider Secrets
* 迁移：Flyway；种子数据仅 dev

# 10) 测试策略

* 后端：单测（Junit5 + Mockito）、集成（Testcontainers Postgres + MinIO/S3 mock）、契约测试（OpenAPI）
* 前端：Vitest + Vue Testing Library；Cypress 关键流程（注册/发帖/下单/支付回调模拟）
* 性能：k6 / JMeter（关键接口 P95 目标）
* 可用性：可访问性检查（axe），移动端交互检查（iOS 真机）

# 11) 安全与合规基线

* JWT + Refresh；密码/敏感数据加盐哈希；CORS 最小化
* 限流 + IP/设备指纹（轻量）
* 文件白名单（MIME/扩展名/尺寸）+ 病毒扫描（可延后）
* 日志脱敏；支付仅走 Stripe；遵循澳洲消费者法与隐私要求
* 争议与退款流程留接口
