# 手机端数据模型

对应 Flyway V1–V5。图中展示关键字段，完整约束以 [迁移脚本](../src/main/resources/db/migration) 为准。

```mermaid
erDiagram
    APP_USER ||--o{ ITEM : sells
    CATEGORY o|--o{ CATEGORY : contains
    CATEGORY ||--o{ ITEM : groups
    ITEM ||--o{ ITEM_IMAGE : displays
    ITEM ||--o{ ENQUIRY : concerns
    APP_USER ||--o{ ENQUIRY : buyer
    APP_USER ||--o{ ENQUIRY : sender
    APP_USER {
        bigint id PK
        varchar email UK
        varchar display_name
        varchar password_hash
        varchar role
        timestamptz created_at
    }
    CATEGORY {
        bigint id PK
        bigint parent_id FK
        varchar slug UK
        boolean active
        varchar name
    }
    ITEM {
        bigint id PK
        bigint seller_id FK
        bigint category_id FK
        varchar title
        text description
        numeric price
        varchar currency
        varchar condition
        varchar status
        bigint revision
        varchar suburb
        varchar state
        varchar postcode
        timestamptz created_at
        timestamptz updated_at
    }
    ITEM_IMAGE {
        bigint id PK
        bigint item_id FK
        varchar object_key UK
        integer sort_order
        bytea jpeg
    }
    ENQUIRY {
        bigint id PK
        bigint item_id FK
        bigint buyer_id FK
        bigint sender_id FK
        varchar body
        timestamptz created_at
    }
```

- 会话由商品 ID 与买家 ID 确定，卖家从商品记录取得。登录用户只能读取自己参与的会话。只有买家可以发起会话。
- 商品发布和图片写入共享事务。图片顺序在同一商品内唯一。发布时要求 1 至 4 张，排序从 0 开始。
- 邮编以四位文本保存，保留前导零。价格使用 AUD，零元表示免费赠送。
- ACTIVE 商品可搜索和询价。SOLD 允许通过原链接查看。REMOVED 不再公开展示，历史消息保留。
- 卖家通过 `PUT /api/items/{id}?revision=当前版本号` 提交完整商品资料（JSON，不含图片）。编辑和状态变更都会递增 revision。仅本人在售商品允许编辑，版本冲突或已售出返回 409，非本人或已移除返回 404。原商品 ID、图片和会话保持不变。
