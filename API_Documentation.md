# RAG 知识库问答系统 - API 接口文档

> **适用版本**: 0.0.1-SNAPSHOT
> **基础 URL**: `http://localhost:8080`
> **文档生成日期**: 2026-05-18

---

## 目录

1. [通用说明](#1-通用说明)
2. [认证模块](#2-认证模块)
3. [用户管理模块](#3-用户管理模块)
4. [知识库管理模块](#4-知识库管理模块)
5. [文件上传模块](#5-文件上传模块)
6. [文档模块](#6-文档模块)
7. [AI 对话模块](#7-ai-对话模块)
8. [数据模型参考](#8-数据模型参考)
9. [错误码说明](#9-错误码说明)

---

## 1. 通用说明

### 1.1 认证机制

系统采用 **Token + Redis** 认证方式：

- 除 `/login` 接口外，**所有接口都需要认证**。
- 登录成功后返回一个 token，后续请求须在请求头中携带：`Authorization: {token}`
- Token 有效期 **30 分钟**，每次请求会自动续期。
- Token 存储在 Redis 中，格式为 `login:token:{token}` → Hash（存储用户信息）

### 1.2 通用请求头

| Header 名称      | 是否必填 | 说明                  |
| ---------------- | -------- | --------------------- |
| `Authorization`  | 是*      | 登录成功后返回的 token |
| `Content-Type`   | 视接口定 | 一般为 `application/json`，上传文件为 `multipart/form-data` |

> *`POST /login` 接口不需要 `Authorization` 头。

### 1.3 通用响应格式

#### 成功响应

成功响应直接返回数据，HTTP 状态码为 **200**：

- 查询接口返回 JSON 对象或数组
- 增删改接口返回成功消息字符串（如 `"知识库创建成功"`）

#### 错误响应

错误响应对应非 200 HTTP 状态码，Body 格式如下：

```json
{
  "status": 500,
  "error": "服务器出现异常！",
  "message": "具体异常信息",
  "exception": "java.lang.RuntimeException"
}
```

常见 HTTP 状态码：

| 状态码 | 含义                         |
| ------ | ---------------------------- |
| 200    | 成功                         |
| 400    | 请求参数错误 / 业务校验失败   |
| 401    | 未登录或 token 无效/已过期   |
| 403    | 无权限操作（非本人资源）     |
| 500    | 服务器内部错误               |

### 1.4 跨域说明

服务端端口为 **8080**。前端开发时需配置代理或将前端静态资源部署到同一端口。

---

## 2. 认证模块

### 2.1 登录

```
POST /login
```

- **认证要求**: 否
- **Content-Type**: `application/json`

**请求参数** (JSON Body):

| 字段     | 类型   | 必填 | 说明   |
| -------- | ------ | ---- | ------ |
| username | string | 是   | 用户名 |
| password | string | 是   | 密码   |

> 密码使用 BCrypt 加密存储，登录时进行密文比对。

**请求示例**:

```json
{
  "username": "admin",
  "password": "123456"
}
```

**成功响应** (200):

```
字符串，值为 token（UUID 无连字符格式，如 "a1b2c3d4e5f67890..."）
```

> 前端应将该 token 持久化存储（如 localStorage），后续每次请求都携带在 `Authorization` 头中。

**错误响应**:

| 状态码 | Body                      | 说明             |
| ------ | ------------------------- | ---------------- |
| 401    | `"该用户不存在!"`          | 用户名未注册     |
| 401    | `"用户名或密码错误!"`      | 密码不匹配       |

---

### 2.2 登出

```
POST /login/logout
```

- **认证要求**: 是

**请求头**:

| Header 名称      | 必填 | 说明                  |
| ---------------- | ---- | --------------------- |
| `Authorization`  | 是   | 当前登录的 token |

**成功响应** (200):

```
"退出登录成功"
```

**错误响应**:

| 状态码 | Body                      | 说明               |
| ------ | ------------------------- | ------------------ |
| 400    | `"Token 不能为空"`         | 未传 Authorization |
| 401    | `"Token 无效或已过期"`     | token 已失效       |

---

## 3. 用户管理模块

> **Base Path**: `/user`

### 3.1 获取当前登录用户

```
GET /user/me
```

- **认证要求**: 是

**成功响应** (200):

```json
{
  "id": 1,
  "username": "admin",
  "password": null,
  "nickname": "管理员",
  "email": "admin@example.com",
  "status": 1,
  "createTime": "2026-01-01T10:00:00",
  "updateTime": "2026-05-18T08:30:00",
  "deleted": 0
}
```

> `password` 字段在响应中可能为 null（取决于 MyBatis-Plus 查询时是否排除）。

---

### 3.2 获取用户列表

```
GET /user/listAll
```

- **认证要求**: 是

**成功响应** (200):

```json
[
  {
    "id": 1,
    "username": "admin",
    "nickname": "管理员",
    "email": "admin@example.com",
    "status": 1,
    "createTime": "2026-01-01T10:00:00",
    "updateTime": "2026-05-18T08:30:00",
    "deleted": 0
  }
]
```

> 仅返回 `deleted=0`（未删除）的用户。

---

### 3.3 根据 ID 获取用户

```
GET /user/{id}
```

- **认证要求**: 是

**路径参数**:

| 参数 | 类型 | 必填 | 说明   |
| ---- | ---- | ---- | ------ |
| id   | Long | 是   | 用户ID |

**成功响应** (200):

```json
{
  "id": 1,
  "username": "admin",
  "nickname": "管理员",
  "email": "admin@example.com",
  "status": 1,
  "createTime": "2026-01-01T10:00:00",
  "updateTime": "2026-05-18T08:30:00",
  "deleted": 0
}
```

**错误响应**:

| 状态码 | Body   | 说明             |
| ------ | ------ | ---------------- |
| 400    | `null` | 用户不存在或已删除 |

---

### 3.4 新增用户

```
POST /user/add
```

- **认证要求**: 是
- **Content-Type**: `application/json`

**请求参数** (JSON Body):

```json
{
  "username": "newuser",
  "password": "123456",
  "nickname": "新用户",
  "email": "newuser@example.com",
  "status": 1
}
```

| 字段     | 类型    | 必填 | 说明                     |
| -------- | ------- | ---- | ------------------------ |
| username | string  | 是   | 用户名（全局唯一）        |
| password | string  | 是   | 密码（明文，后端 BCrypt 加密存储） |
| nickname | string  | 否   | 昵称                     |
| email    | string  | 否   | 邮箱                     |
| status   | integer | 否   | 状态：1=正常，0=禁用（默认为1） |

**成功响应** (200):

```
"用户创建成功"
```

**错误响应**:

| 状态码 | Body           | 说明                 |
| ------ | -------------- | -------------------- |
| 400    | `"用户名已存在"` | 用户名已被占用       |
| 400    | `"用户创建失败"` | 数据库写入失败       |

---

### 3.5 修改用户

```
PUT /user/update
```

- **认证要求**: 是
- **Content-Type**: `application/json`

**请求参数** (JSON Body):

```json
{
  "id": 2,
  "username": "updateduser",
  "nickname": "新昵称",
  "email": "newemail@example.com",
  "status": 0
}
```

| 字段     | 类型    | 必填 | 说明                           |
| -------- | ------- | ---- | ------------------------------ |
| id       | Long    | 是   | 用户ID（定位要修改的记录）      |
| username | string  | 否   | 新用户名（如修改，需保持唯一）  |
| password | string  | 否   | 新密码                         |
| nickname | string  | 否   | 新昵称                         |
| email    | string  | 否   | 新邮箱                         |
| status   | integer | 否   | 状态：1=正常，0=禁用           |

> 未传的字段不会被更新。

**成功响应** (200):

```
"用户更新成功"
```

**错误响应**:

| 状态码 | Body           | 说明                          |
| ------ | -------------- | ----------------------------- |
| 400    | `"用户不存在"`   | 目标用户不存在或已删除        |
| 400    | `"用户名已存在"` | 新用户名已被其他用户占用      |
| 400    | `"用户更新失败"` | 数据库更新失败                |

---

### 3.6 删除用户（逻辑删除）

```
DELETE /user/delete/{id}
```

- **认证要求**: 是

**路径参数**:

| 参数 | 类型 | 必填 | 说明   |
| ---- | ---- | ---- | ------ |
| id   | Long | 是   | 用户ID |

**成功响应** (200):

```
"用户删除成功"
```

**错误响应**:

| 状态码 | Body           | 说明             |
| ------ | -------------- | ---------------- |
| 400    | `"用户不存在"`   | 用户不存在或已删 |
| 400    | `"用户删除失败"` | 数据库更新失败   |

> 删除为逻辑删除（设置 `deleted=1`），数据不会从数据库物理删除。

---

## 4. 知识库管理模块

> **Base Path**: `/knowledgeBase`

### 4.1 获取知识库列表

```
GET /knowledgeBase/listAll
```

- **认证要求**: 是

**成功响应** (200):

```json
[
  {
    "id": 1,
    "userId": 1,
    "name": "技术文档库",
    "description": "存放公司内部技术文档",
    "docCount": 5,
    "createTime": "2026-01-15T14:30:00",
    "updateTime": "2026-05-18T09:00:00",
    "deleted": 0
  }
]
```

> 返回所有 `deleted=0` 的知识库，按更新时间降序排列。

---

### 4.2 新增知识库

```
POST /knowledgeBase/add
```

- **认证要求**: 是
- **Content-Type**: `application/json`

**请求参数** (JSON Body):

```json
{
  "name": "产品FAQ",
  "description": "产品常见问题解答"
}
```

| 字段        | 类型   | 必填 | 说明     |
| ----------- | ------ | ---- | -------- |
| name        | string | 是   | 知识库名称 |
| description | string | 否   | 知识库描述 |

> `userId` 从当前登录用户自动获取，`docCount` 默认为 0，`createTime` 和 `updateTime` 自动填充。

**成功响应** (200):

```
"知识库创建成功"
```

**错误响应**:

| 状态码 | Body             | 说明         |
| ------ | ---------------- | ------------ |
| 400    | `"知识库创建失败"` | 数据库写入失败 |

---

### 4.3 修改知识库

```
PUT /knowledgeBase/update
```

- **认证要求**: 是
- **Content-Type**: `application/json`

**请求参数** (JSON Body):

```json
{
  "id": 1,
  "name": "技术文档库（已更新）",
  "description": "更新后的描述信息"
}
```

| 字段        | 类型   | 必填 | 说明                         |
| ----------- | ------ | ---- | ---------------------------- |
| id          | Long   | 是   | 知识库ID                     |
| name        | string | 否   | 新名称                       |
| description | string | 否   | 新描述                       |

> 只能修改自己创建的知识库，否则返回 403。

**成功响应** (200):

```
"知识库更新成功"
```

**错误响应**:

| 状态码 | Body               | 说明                            |
| ------ | ------------------ | ------------------------------- |
| 400    | `"知识库不存在"`     | 目标知识库不存在或已删除         |
| 403    | `"无权限操作此知识库"` | 不能修改他人创建的知识库         |
| 400    | `"知识库更新失败"`   | 数据库更新失败                   |

---

### 4.4 删除知识库（逻辑删除）

```
DELETE /knowledgeBase/delete/{id}
```

- **认证要求**: 是

**路径参数**:

| 参数 | 类型 | 必填 | 说明     |
| ---- | ---- | ---- | -------- |
| id   | Long | 是   | 知识库ID |

> 只能删除自己创建的知识库，否则返回 403。

**成功响应** (200):

```
"知识库删除成功"
```

**错误响应**:

| 状态码 | Body               | 说明                  |
| ------ | ------------------ | --------------------- |
| 400    | `"知识库不存在"`     | 知识库不存在或已删除  |
| 403    | `"无权限操作此知识库"` | 不能删除他人的知识库  |
| 400    | `"知识库删除失败"`   | 数据库更新失败        |

---

## 5. 文件上传模块

> **Base Path**: `/uploadFile`
>
> 文件上传流程：
> 1. 上传文件到 MinIO 对象存储
> 2. 将文件元数据写入 MySQL (`kb_document` 表)
> 3. 使用 Apache Tika 解析文档内容（支持 PDF/Word/TXT/HTML 等 200+ 格式）
> 4. 按 512 token 切片（相邻切片 100 token 重叠）
> 5. 调用嵌入模型生成向量
> 6. 向量 + 元数据存入 Redis Stack
> 7. 切片记录写入 MySQL (`kb_document_chunk` 表)

### 5.1 上传文件

```
POST /uploadFile/upload
```

- **认证要求**: 是
- **Content-Type**: `multipart/form-data`

**请求参数** (Form Data):

| 参数 | 类型   | 必填 | 说明                           |
| ---- | ------ | ---- | ------------------------------ |
| file | File   | 是   | 上传的文件（最大 50MB）        |
| kbId | string | 是   | 目标知识库 ID（如 `"1"`）      |

> 支持格式：PDF、Word (.doc/.docx)、TXT、HTML、Markdown 等（Apache Tika 支持 200+ 种格式）。

**请求示例** (curl):

```bash
curl -X POST http://localhost:8080/uploadFile/upload \
  -H "Authorization: {token}" \
  -F "file=@/path/to/document.pdf" \
  -F "kbId=1"
```

**成功响应** (200):

```
"文件上传成功，对象名称: a1b2c3d4.pdf，文档ID: 10，共切分为 15 个片段"
```

> 响应字符串格式为：`文件上传成功，对象名称: {objectName}，文档ID: {docId}，共切分为 {chunkCount} 个片段`

**失败响应** (500):

```
"文件上传失败: {具体错误信息}"
```

---

### 5.2 获取文件临时访问 URL

```
GET /uploadFile/getUrl?objectName={objectName}
```

- **认证要求**: 是

**请求参数** (Query):

| 参数       | 类型   | 必填 | 说明                      |
| ---------- | ------ | ---- | ------------------------- |
| objectName | string | 是   | MinIO 中的文件对象名称     |

> `objectName` 即上传接口返回的"对象名称"（格式如 `a1b2c3d4.pdf`）。临时 URL 有效期为 **1 天（1440 分钟）**。

**成功响应** (200):

```
"http://localhost:9000/ragknowledgebasesystem/a1b2c3d4.pdf?X-Amz-Algorithm=..."
```

**失败响应** (500):

```
"获取文件URL失败: {具体错误信息}"
```

---

### 5.3 删除文件

```
DELETE /uploadFile/delete?objectName={objectName}
```

- **认证要求**: 是

**请求参数** (Query):

| 参数       | 类型   | 必填 | 说明                      |
| ---------- | ------ | ---- | ------------------------- |
| objectName | string | 是   | MinIO 中的文件对象名称     |

> 此操作会依次执行：
> 1. 删除 MinIO 中的文件
> 2. 逻辑删除 MySQL 中的文档记录
> 3. 删除 Redis 中的向量数据
> 4. 删除 MySQL 中的切片记录

**成功响应** (200):

```
"文件删除成功，文档ID: 10"
```

**失败响应**:

| 状态码 | Body                                           | 说明                              |
| ------ | ---------------------------------------------- | --------------------------------- |
| 500    | `"文档不存在: {objectName}"`                     | 文档记录不存在                     |
| 500    | `"文件删除失败: {错误信息}"`                     | MinIO 或 MySQL 操作失败            |
| 500    | `"文档已删除，但切片清理失败，请联系管理员。错误: {信息}"` | 文档已删但向量/切片清理失败，需人工处理 |

---

## 6. 文档模块

> **Base Path**: `/document`

### 6.1 根据知识库 ID 查询文档列表

```
GET /document/list/{kbId}
```

- **认证要求**: 是

**路径参数**:

| 参数 | 类型 | 必填 | 说明     |
| ---- | ---- | ---- | -------- |
| kbId | Long | 是   | 知识库ID |

**成功响应** (200):

```json
[
  {
    "id": 10,
    "kbId": 1,
    "userId": 1,
    "fileName": "产品手册.pdf",
    "fileUrl": "a1b2c3d4.pdf",
    "fileSize": 204800,
    "fileType": "pdf",
    "chunkCount": 15,
    "status": "DONE",
    "errorMsg": null,
    "createTime": "2026-05-18T10:00:00",
    "updateTime": "2026-05-18T10:01:00",
    "deleted": 0
  }
]
```

> 仅返回 `deleted=0` 的文档。`status` 为 `DONE` 表示文档已完成向量化入库，可以被检索到。

**文档状态说明**:

| 状态        | 说明               |
| ----------- | ------------------ |
| `PENDING`   | 上传成功，等待处理  |
| `PROCESSING` | 正在解析/向量化中   |
| `DONE`      | 入库完成，可被检索  |
| `FAILED`    | 处理失败           |

---

## 7. AI 对话模块

> **Base Path**: `/chatClient`

### 7.1 AI 对话（SSE 流式响应）

```
GET /chatClient/chat?question={question}&kbId={kbId}&sessionId={sessionId}
```

- **认证要求**: 是
- **响应类型**: `text/event-stream`（SSE 流式）

**请求参数** (Query String):

| 参数      | 类型   | 必填 | 说明                                                    |
| --------- | ------ | ---- | ------------------------------------------------------- |
| question  | string | 是   | 用户当前问题                                             |
| kbId      | Long   | 是   | 知识库 ID（RAG 检索范围限定在该知识库内）                 |
| sessionId | Long   | 否   | 会话 ID。不传则自动创建新会话，传已有 sessionId 则继续历史对话 |

**技术原理**：

1. 系统从 Redis 向量数据库中检索与问题最相关的 top 5 个文本片段（相似度阈值 ≥ 0.5）
2. 将检索到的文本片段作为 `{context}` 注入 Prompt
3. 加载该会话最近 20 条历史消息作为 `{history}` 注入
4. 调用大模型（千问 qwen-plus）生成回答
5. 回答以 SSE 流式返回，同时自动保存用户问题和 AI 回答到数据库

**请求示例**:

```
GET /chatClient/chat?question=产品退货流程是怎样的？&kbId=1&sessionId=5
```

**SSE 流式响应格式**:

```
data: 产品
data: 退货
data: 流程
data: 如下
data: ：
data: ...
```

> 每个 SSE 事件为一个文本片段 token，前端需要按顺序拼接成完整回答。

**自动持久化行为**:
- 若未传 `sessionId`，自动创建新会话（标题取问题前 30 个字符）
- 用户问题自动保存为 `role=user` 的消息
- AI 完整回答保存为 `role=assistant` 的消息，`source_info` 字段包含检索来源
- 若传入已有 `sessionId`，继续该会话的历史对话

**会话跨知识库隔离**:
- 会话与知识库绑定，不能跨知识库复用。若传入的 `sessionId` 对应的 kbId 与当前 kbId 不一致，系统会自动创建新会话。

---

## 8. 数据模型参考

### 8.1 User（用户）

| 字段       | 类型          | 说明                     |
| ---------- | ------------- | ------------------------ |
| id         | Long          | 主键，自增               |
| username   | String        | 用户名（唯一）           |
| password   | String        | BCrypt 加密后的密码       |
| nickname   | String        | 昵称                     |
| email      | String        | 邮箱                     |
| status     | Integer       | 状态：1=正常，0=禁用     |
| createTime | LocalDateTime | 创建时间                 |
| updateTime | LocalDateTime | 更新时间                 |
| deleted    | Integer       | 逻辑删除：0=未删，1=已删 |

### 8.2 KnowledgeBase（知识库）

| 字段        | 类型          | 说明                       |
| ----------- | ------------- | -------------------------- |
| id          | Long          | 主键，自增                 |
| userId      | Long          | 创建人 ID                  |
| name        | String        | 知识库名称                 |
| description | String        | 描述                       |
| docCount    | Integer       | 文档数量（冗余字段）        |
| createTime  | LocalDateTime | 创建时间                   |
| updateTime  | LocalDateTime | 更新时间                   |
| deleted     | Integer       | 逻辑删除：0=未删，1=已删   |

### 8.3 Document（文档）

| 字段       | 类型          | 说明                                                  |
| ---------- | ------------- | ----------------------------------------------------- |
| id         | Long          | 主键，自增                                            |
| kbId       | Long          | 所属知识库 ID                                         |
| userId     | Long          | 上传用户 ID                                           |
| fileName   | String        | 原始文件名                                            |
| fileUrl    | String        | MinIO 中的对象名（UUID + 扩展名）                      |
| fileSize   | Long          | 文件大小（字节）                                       |
| fileType   | String        | 文件类型：pdf/docx/txt/html/md                        |
| chunkCount | Integer       | 切片数量                                              |
| status     | String        | 处理状态：PENDING / PROCESSING / DONE / FAILED |
| errorMsg   | String        | 失败原因（仅 FAILED 状态时）                          |
| createTime | LocalDateTime | 创建时间                                              |
| updateTime | LocalDateTime | 更新时间                                              |
| deleted    | Integer       | 逻辑删除：0=未删，1=已删                              |

### 8.4 DocumentChunk（文档切片）

| 字段           | 类型          | 说明                                |
| -------------- | ------------- | ----------------------------------- |
| id             | Long          | 主键，自增                          |
| docId           | Long          | 所属文档 ID                         |
| kbId           | Long          | 所属知识库 ID（冗余）               |
| springAiDocId  | String        | Spring AI 生成的向量唯一 ID（UUID） |
| chunkIndex     | Integer       | 切片序号（从 0 开始）               |
| chunkContent   | String        | 切片原文（调试和溯源用）            |
| createTime     | LocalDateTime | 创建时间                            |

### 8.5 ChatSession（对话会话）

| 字段       | 类型          | 说明                            |
| ---------- | ------------- | ------------------------------- |
| id         | Long          | 主键，自增                      |
| userId     | Long          | 用户 ID                         |
| kbId       | Long          | 关联的知识库 ID                 |
| title      | String        | 会话标题（取首条问题前 30 字符） |
| createTime | LocalDateTime | 创建时间                        |
| updateTime | LocalDateTime | 更新时间（最后一条消息时间）     |
| deleted    | Integer       | 逻辑删除：0=未删，1=已删        |

### 8.6 ChatMessage（对话消息）

| 字段       | 类型          | 说明                                                         |
| ---------- | ------------- | ------------------------------------------------------------ |
| id         | Long          | 主键，自增                                                   |
| sessionId  | Long          | 所属会话 ID                                                  |
| role       | String        | 角色：`user`（用户提问）/ `assistant`（AI 回答）              |
| content    | String        | 消息内容                                                     |
| sourceInfo | String (JSON) | 答案溯源信息，JSON 数组。仅 `assistant` 消息有值              |
| tokenCount | Integer       | 消耗 token 数（预留字段）                                     |
| createTime | LocalDateTime | 创建时间                                                     |

**sourceInfo JSON 格式**:

```json
[
  {
    "docId": "10",
    "fileName": "产品手册.pdf",
    "chunkIndex": 3,
    "score": 0.92
  },
  {
    "docId": "10",
    "fileName": "产品手册.pdf",
    "chunkIndex": 5,
    "score": 0.85
  }
]
```

### 8.7 LoginDto（登录请求体）

| 字段     | 类型   | 说明   |
| -------- | ------ | ------ |
| username | string | 用户名 |
| password | string | 密码   |

---

## 9. 错误码说明

| HTTP 状态码 | 典型消息                                 | 触发场景                            |
| ----------- | ---------------------------------------- | ----------------------------------- |
| 400         | `"用户名已存在"`                          | 新增/修改用户时用户名冲突            |
| 400         | `"用户不存在"`                            | 查询/更新/删除不存在的用户           |
| 400         | `"知识库不存在"`                          | 操作不存在的知识库                   |
| 400         | `"Token 不能为空"`                        | 登出时未传 Authorization 头          |
| 401         | （无 Body，拦截器直接返回 401 状态码）     | 未登录或 token 过期/无效             |
| 401         | `"该用户不存在!"`                         | 登录时用户名不存在                   |
| 401         | `"用户名或密码错误!"`                     | 登录时密码错误                       |
| 401         | `"Token 无效或已过期"`                    | 登出时 token 已失效                  |
| 403         | `"无权限操作此知识库"`                    | 修改/删除他人创建的知识库             |
| 500         | `"文件上传失败: ..."`                     | 文件上传过程中异常                   |
| 500         | `"文档不存在: ..."`                       | 删除不存在的文件                     |
| 500         | `{"error": "服务器出现异常！", ...}`      | 通用服务端未捕获异常                 |

---

## 附录 A: AI 对话 Prompt 模板

系统使用以下 Prompt 模板指导 AI 回答行为：

```
你是一个专业的企业知识库问答助手。

## 你的能力边界
- 你只能基于参考内容来回答问题
- 你没有互联网访问能力，也不会使用参考内容以外的知识
- 你可以结合对话历史理解上下文，但仍只依据参考内容内容作答

## 回答规则
1. 严格基于下方"参考内容"回答，内容中有明确依据才能给出结论。
2. 若参考内容不足以回答问题，回复："当前知识库中未找到相关信息，建议补充相关文档后重试。" 不要强行回答。
3. 若问题涉及多个文档片段，综合各片段内容后给出完整回答。
4. 回答结尾用"**参考来源：**"列出你使用了哪些片段（片段编号：内容）。
5. 语气专业、简洁，使用中文回答。

## 参考内容
{context}

## 历史对话
{history}

## 当前问题
{question}
```

- `{context}` — 自动替换为 RAG 检索到的 Top 5 文档片段
- `{history}` — 替换为该会话最近 20 条历史消息
- `{question}` — 当前用户问题

## 附录 B: 前端实现要点

1. **Token 管理**: 登录成功后存储 token，设置 Axios/Fetch 拦截器自动携带 `Authorization` 头
2. **流式对话**: 使用 `EventSource` 或 `fetch` + `ReadableStream` 接收 SSE 流式响应，实时渲染打字效果
3. **文件上传**: 使用 `FormData` 封装文件和 kbId
4. **会话管理**: 首次提问不传 `sessionId`，系统自动创建；记录返回的 `sessionId` 用于后续追问
5. **知识库隔离**: 切换知识库时，需要使用该知识库下的 `sessionId`，不能跨知识库混用会话
6. **文件下载/预览**: 通过 `/uploadFile/getUrl` 获取临时 URL 后，前端用 `<a>` 标签下载或 `<iframe>` 预览
