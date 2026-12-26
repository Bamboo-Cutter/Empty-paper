# 空纸手机端 · 本地运行

第一版针对 iPhone，界面使用澳洲英语，金额使用澳元。支持浏览商品、关键词搜索、分类和州筛选、价格排序、本机收藏、注册登录、发布多图商品、买卖双方私信、标记售出、重新上架和移除。交易双方自行协商交接，平台暂不收款。

## VS Code 联调

从仓库根目录打开两个终端。安装 JDK 17 或 21、Maven 3.9、Node.js 22.12+ 或 24、Docker Desktop。用同一终端设置环境变量并运行对应进程。

### 终端一 · PostgreSQL 和 Java

Windows PowerShell

```powershell
cd backend
docker compose up -d --wait
$key = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($key)
$rng.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($key)
mvn spring-boot:run
```

macOS 或 Linux

```bash
cd backend
docker compose up -d --wait
export JWT_SECRET="$(openssl rand -base64 32)"
mvn spring-boot:run
```

首次启动时 Flyway 自动执行五次迁移，创建五张表并写入七个类目。[健康检查](http://localhost:8080/actuator/health) 应显示 UP。[Swagger UI](http://localhost:8080/swagger-ui/index.html) 可直接查看接口。Docker 的 .env 只由 Compose 读取，自定义数据库参数时也要为 Java 进程设置同名变量。改动密钥会使旧凭证失效。

### 终端二 · 手机界面

```bash
cd mobile
npm ci
npm run dev
```

在本机浏览器打开 http://localhost:5173 ，使用开发者工具的设备模拟模式，选择 390 × 844。开发服务器将 /api 转发给本机 8080 端口。此模式用于调试同一个手机客户端。

希望预填数据时，在后端启动后、数据库里还没有上架商品时，于 mobile 目录运行一次 `node scripts/demo.mjs`。该脚本从 Unsplash 下载七张照片，创建随机测试卖家并写入七条示例商品，仅用于本机开发。没有网络时直接注册并自行发布。示例账户不用于登录。

### 双账户验收

1. 在普通窗口点击 Sell，选择 Create account，注册卖家。在发布页添加 1 至 4 张照片，填写商品资料、价格、所在州、郊区和四位邮编。发布后检查详情页和图片滑动。
2. 用无痕窗口注册买家。搜索刚发布的商品，点击心形收藏，在 Saved 中查看。打开商品并点击 Message seller 发送询价。
3. 卖家在 Inbox 查看并回复。消息页前台每 8 秒刷新一次，也可以手动刷新。买家不能修改卖家的商品。
4. 卖家在 You 中选择在售商品，点击 Edit listing 调整价格、标题、分类、成色、描述和取货区域，保存后检查原图与对话。重复打开并取消编辑，确认改动未写入。再依次试用 Mark as sold 和 Relist item。售出后商品从搜索结果消失。Remove listing 会隐藏商品和图片，已有聊天保留只读记录。

### 测试与构建

- 在 backend 执行 `mvn test`。默认通过 Testcontainers 使用独立 PostgreSQL 16。也可以将 EP_DISPOSABLE_TEST_JDBC_URL 指向一个空的、专门用于测试的 PostgreSQL 数据库，同时设置 DB_USER 和 DB_PASSWORD。测试运行迁移并写入记录，不要指向现有业务库。
- 在 mobile 执行 `npm run build` 做类型检查和生产构建。数据库与应用之间的关系见 [ER 图](backend/docs/ERD.md)。
- 停止 Java 和 Vite 可使用 Ctrl+C。在 backend 运行 `docker compose down` 停止数据库，保留数据卷。

## iPhone 工程

仓库包含使用 Swift Package Manager 的 Xcode 工程。真机流程需要 macOS、Xcode、签名团队，以及手机可访问且证书可信的 HTTPS 接口服务。先在 mobile/.env.local 中设置 `VITE_API_BASE=https://你的后端域名`，不要带 /api。后端的 CORS_ORIGINS 需包含 `capacitor://localhost`。客户端只填写接口地址，不得放入后端密钥。

```bash
cd mobile
npm ci
npm run ios:sync
npm run ios:open
```

在 Xcode 中选择 App target 的 Signing & Capabilities，设置 Team 和可用的 Bundle Identifier。当前标识 au.com.emptypaper.market 为开发占位。选择 iPhone 运行，验证相册、拍照、键盘和安全区。修改前端代码或环境变量后重新同步。仓库未包含签名或 IPA。

## 当前边界

- JWT 有效期 15 分钟，保存在内存中。重载或过期需重新登录。收藏使用设备本地存储，同一设备各账户共享。
- 发布接口接收 multipart 请求，其中 item 是 JSON 部分，photos 为重复的文件部分。单图上限 4 MB，校验 JPEG 或 PNG 后重新编码，压缩结果存入 PostgreSQL。暂未接入 S3。移除为软删除，不物理删除图片。
- 生产配置使用 prod profile，要求显式设置 DATABASE_URL（JDBC 格式）、DB_USER、DB_PASSWORD、JWT_SECRET、CORS_ORIGINS。部署前还需落实请求限流、内容审核、举报与屏蔽、账号注销、隐私和数据保留策略。当前版本只用于开发联调，未部署到公网。

## 管理商品分类

拥有 ADMIN 角色的账号重新登录后，从 You → Manage categories 进入。普通注册账号默认为 USER，没有管理权限。不会自动创建管理员。

- 右上角加号新增分类，点击已有分类可以改名。名称去掉首尾空白后不区分大小写，同名停用分类也会阻止重复创建。改名保留分类 ID 和 slug。
- Deactivate 仅停用未关联商品或子分类的分类。已售、已移除的商品仍计入关联数量。至少要保留一个可用分类。点击 Restore 可恢复原分类。
- 重新进入 Explore 和 Sell 查看可用分类。已打开的旧表单如果选中刚停用的分类，提交会被拒绝，请重新打开表单。
- 管理接口为 GET / POST `/api/admin/categories`、PUT `/api/admin/categories/{id}` 和 PATCH `/api/admin/categories/{id}?active=false`（恢复用 true）。新增和改名传入 JSON 对象 `{"name":"Instruments"}`。
