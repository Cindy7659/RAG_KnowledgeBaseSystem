-- =====================================================================
-- 企业知识库问答系统 - 数据库建表语句（MySQL 8.0+）
-- =====================================================================

CREATE
    DATABASE IF NOT EXISTS kb_system DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE
    kb_system;


-- ---------------------------------------------------------------------
-- 1. 用户表
-- ---------------------------------------------------------------------
CREATE TABLE sys_user
(
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    username    VARCHAR(64)  NOT NULL COMMENT '用户名',
    password    VARCHAR(255) NOT NULL COMMENT '密码（BCrypt 加密）',
    nickname    VARCHAR(64) COMMENT '昵称',
    email       VARCHAR(128) COMMENT '邮箱',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态 1=正常 0=禁用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0=未删 1=已删',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) COMMENT ='用户表';


-- ---------------------------------------------------------------------
-- 2. 知识库表 -- 一个用户可以创建多个知识库（如"HR手册"、"技术文档"、"产品FAQ"）
-- ---------------------------------------------------------------------
CREATE TABLE kb_knowledge_base
(
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT       NOT NULL COMMENT '创建人 ID',
    name        VARCHAR(128) NOT NULL COMMENT '知识库名称',
    description VARCHAR(512) COMMENT '描述',
    doc_count   INT          NOT NULL DEFAULT 0 COMMENT '文档数量（冗余字段，方便展示）',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_user_id (user_id)
) COMMENT ='知识库表';


-- ---------------------------------------------------------------------
-- 3. 文档表
--    记录上传文件的元数据和处理状态
--    注意：向量数据存在 Redis Stack，这里只存"档案信息"
-- ---------------------------------------------------------------------
CREATE TABLE kb_document
(
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    kb_id       BIGINT       NOT NULL COMMENT '所属知识库 ID',
    file_name   VARCHAR(255) NOT NULL COMMENT '原始文件名',
    file_url    VARCHAR(512) NOT NULL COMMENT '文件在 MinIO 中的路径',
    file_size   BIGINT       NOT NULL DEFAULT 0 COMMENT '文件大小（字节）',
    file_type   VARCHAR(32)  NOT NULL COMMENT '文件类型：pdf/docx/txt/html/md',
    chunk_count INT          NOT NULL DEFAULT 0 COMMENT '切片数量（入库完成后更新）',
    -- 处理状态：文档入库是异步操作，需要状态跟踪
    -- PENDING    = 上传成功，等待处理
    -- PROCESSING = 正在解析/向量化
    -- DONE       = 入库完成，可以被检索
    -- FAILED     = 处理失败
    status      VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT '处理状态：PENDING/PROCESSING/DONE/FAILED',
    error_msg   VARCHAR(512) COMMENT '失败原因',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_kb_id (kb_id),
    KEY idx_kb_id_status (kb_id, status) -- 按知识库查未完成文档时走这个索引
) COMMENT ='文档表';


-- ---------------------------------------------------------------------
-- 4. 文档切片表（关键！）
--    存储每个 chunk 对应的 Spring AI Document ID
--    用途：删除文档时，需要拿着这些 ID 去 Redis 删向量
--    向量数据在 Redis 里，Spring AI 按 Document ID 删除。
--    但 Document ID 是入库时由 Spring AI 自动生成的 UUID，
--    我们必须在这里记录下来，否则文档删除后向量数据无法清理。
-- ---------------------------------------------------------------------
CREATE TABLE kb_document_chunk
(
    id               BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    doc_id           BIGINT      NOT NULL COMMENT '所属文档 ID',
    kb_id            BIGINT      NOT NULL COMMENT '所属知识库 ID（冗余，方便批量删除）',
    -- Spring AI 入库时为每个 chunk 生成的 UUID，对应 Redis 里的 key
    -- 格式：kb-docs:{spring_ai_doc_id}
    spring_ai_doc_id VARCHAR(64) NOT NULL COMMENT 'Spring AI 生成的向量 ID（对应 Redis key）',
    chunk_index      INT         NOT NULL COMMENT '切片序号（第几片）',
    chunk_content    TEXT COMMENT '切片原文（可选，存下来方便调试和溯源展示）',
    create_time      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_doc_id (doc_id),
    KEY idx_kb_id (kb_id),
    UNIQUE KEY uk_spring_doc_id (spring_ai_doc_id) -- Spring AI Doc ID 全局唯一
) COMMENT ='文档切片表（记录向量 ID，用于删除向量）';



-- ---------------------------------------------------------------------
-- 5. 对话会话表
--    一个用户可以在同一知识库下开启多个会话（类似 ChatGPT 的多个对话窗口）
-- ---------------------------------------------------------------------
CREATE TABLE chat_session
(
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT   NOT NULL COMMENT '用户 ID',
    kb_id       BIGINT   NOT NULL COMMENT '关联的知识库 ID',
    title       VARCHAR(255) COMMENT '会话标题（可用第一个问题自动生成）',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted     TINYINT  NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_user_id (user_id),
    KEY idx_user_kb (user_id, kb_id),
    KEY idx_update_time (update_time) -- 按最近活跃排序时用
) COMMENT ='对话会话表';


-- ---------------------------------------------------------------------
-- 6. 对话消息表
--    记录每条消息，包含角色、内容和答案溯源信息
-- ---------------------------------------------------------------------
CREATE TABLE chat_message
(
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    session_id  BIGINT      NOT NULL COMMENT '所属会话 ID',
    -- user=用户提问  assistant=AI 回答
    role        VARCHAR(16) NOT NULL COMMENT '角色：user/assistant',
    content     TEXT        NOT NULL COMMENT '消息内容',
    -- 溯源字段：AI 回答时检索到了哪些 chunk，存 JSON 数组
    -- 格式：[{"docId":1,"fileName":"产品手册.pdf","chunkIndex":3,"score":0.92}, ...]
    -- 前端可以据此显示"参考来源"，这是简历上的亮点功能
    source_info JSON COMMENT '答案来源（检索到的切片信息，含相似度分数）',
    token_count INT COMMENT '消耗的 token 数（可选，用于用量统计）',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_session_id (session_id),
    KEY idx_session_create (session_id, create_time) -- 分页查历史消息时用
) COMMENT ='对话消息表';
