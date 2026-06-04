package com.yeyao.Service.Impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yeyao.Entity.DocumentChunk;
import com.yeyao.Mapper.DocumentChunkMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 文档入库服务
 * 流程：MultipartFile → 解析文本 → 切片 → 向量化 → 存入 Redis Stack
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentIngestionService {

    private final VectorStore vectorStore;

    private final DocumentChunkMapper documentChunkMapper;

    // 切片参数（面试时要能解释这两个数字的含义）
    // keepSeparator = true: 保留段落分隔符，让语义更完整

    // 每个 chunk 最多 512 个 token
    private static final int CHUNK_SIZE = 512;
    // 相邻两片的重叠 token 数，防止语义在边界处断裂
    private static final int CHUNK_OVERLAP = 100;
    // 每个文本块允许的最小字符数。若小于此值，可能会与前或后块合并，避免产生过短的碎片块。
    private static final int MIN_CHUNK_SIZE_CHARS = 350;
    // 最终生成的块中，若其字符数小于此阈值，则该块会被丢弃
    private static final int MIN_EMBED_LENGTH = 5;
    // 从单个文本中最多允许生成的块数。超过此限制时，会停止切分并可能丢弃尾部内容。
    private static final int MAX_NUM_CHUNKS = 10000;
    // 段落分隔符
    private static final List<Character> PUNCTUATION_MARKS = List.of('.', '!', '?', '\n');

    /**
     * 核心入库方法
     *
     * @param file  上传的文件（PDF / Word / TXT / HTML 等）
     * @param kbId  知识库 ID（用于后续按知识库过滤检索）
     * @param docId 文档 ID（MySQL 里的记录 ID，用于溯源）
     * @return 实际入库的 chunk 数量
     */
    public int ingest(MultipartFile file, String kbId, String docId) throws IOException {
        // 获取文件名
        String fileName = file.getOriginalFilename();
        log.info("[入库开始] kbId={} docId={} fileName={} size={}KB", kbId, docId, fileName, file.getSize() / 1024);

        // ── Step 1: MultipartFile → Spring AI Resource ────────────────
        // TikaDocumentReader 需要一个 Resource，不能直接接受 MultipartFile
        // 用 ByteArrayResource 包装，同时覆写 getFilename()
        // 这样 Tika 才能根据文件名后缀识别文件类型（如 .pdf .docx）
        Resource resource = new ByteArrayResource(file.getBytes()) {
            @Override
            public String getFilename() {
                return fileName;
            }
        };

        // ── Step 2: 解析文档 → List<Document> ────────────────────────
        // TikaDocumentReader 底层是 Apache Tika，支持 200+ 种格式
        // 它会自动提取正文文本，过滤掉格式标签、页眉页脚等噪音
        List<Document> rawDocs;
        try {
            TikaDocumentReader reader = new TikaDocumentReader(resource);
            rawDocs = reader.get();
        } catch (Exception e) {
            log.error("[解析失败] fileName={} error={}", fileName, e.getMessage());
            throw new RuntimeException("文档解析失败，请检查文件格式是否正确: " + fileName, e);
        }

        if (rawDocs.isEmpty()) {
            log.warn("[解析结果为空] fileName={} 可能是扫描件或空文件", fileName);
            throw new RuntimeException("文档内容为空，无法入库");
        }
        log.info("[解析完成] 提取到 {} 个原始段落", rawDocs.size());

        // ── Step 3: 文本切片 ──────────────────────────────────────────
        // 大模型每次能接收的 token 有限，整篇文章不能一次性塞进去
        // TokenTextSplitter 按 token 数切片，并在相邻切片间保留 overlap
        // 这里的 token 是近似计算（4字符≈1token），不是精确的 BPE token
        TokenTextSplitter splitter = new TokenTextSplitter(
                CHUNK_SIZE,
                MIN_CHUNK_SIZE_CHARS,
                MIN_EMBED_LENGTH,
                MAX_NUM_CHUNKS,
                true,
                PUNCTUATION_MARKS);
        List<Document> chunks = splitter.apply(rawDocs);
        log.info("[切片完成] 共 {} 个 chunk", chunks.size());

        // ── Step 4: 注入业务元数据 ────────────────────────────────────
        // 这一步非常重要！元数据会和向量一起存入 Redis
        // 检索时可以按 kb_id 过滤，只在指定知识库里搜索
        // 答案溯源时可以通过 doc_id / file_name 告诉用户来源
        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);
            chunk.getMetadata().putAll(Map.of(
                    "kb_id", kbId,
                    "doc_id", docId,
                    "file_name", fileName != null ? fileName : "默认文件名",
                    "chunk_index", String.valueOf(i),          // 第几片（溯源时有用）
                    "chunk_total", String.valueOf(chunks.size())
            ));
        }

        // ── Step 5: 向量化 + 存入 Redis Stack ────────────────────────
        // vectorStore.add() 在内部会：
        //   1. 调用嵌入模型把每个 chunk 转成向量
        //   2. 把 {向量, 原始文本, 元数据} 一起写入 Redis Stack
        // Spring AI 帮你把这两步封装好了，不用手动调 EmbeddingModel
        try {
            vectorStore.add(chunks);
        } catch (Exception e) {
            log.error("[向量化/存储失败] docId={} error={}", docId, e.getMessage());
            throw new RuntimeException("向量存储失败，请检查 Redis 连接和 API Key 配置", e);
        }
        // ── Step 6: 将切片信息存入 Mysql ────────────────────────
        List<DocumentChunk> chunkEntities = new ArrayList<>();
        for (Document chunk : chunks) {
            DocumentChunk chunkEntity = new DocumentChunk();
            chunkEntity.setDocId(Long.valueOf(docId));
            chunkEntity.setKbId(Long.valueOf(kbId));
            chunkEntity.setSpringAiDocId(chunk.getId());
            chunkEntity.setChunkIndex(Integer.parseInt(chunk.getMetadata().getOrDefault("chunk_index", "0").toString()));
            chunkEntity.setChunkContent(chunk.getText());
            chunkEntity.setCreateTime(LocalDateTime.now());
            chunkEntities.add(chunkEntity);
        }
        for (DocumentChunk chunkEntity : chunkEntities) {
            documentChunkMapper.insert(chunkEntity);
        }
        log.info("[切片保存到数据库完成] docId={} 保存 {} 个切片记录", docId, chunkEntities.size());
        // 返回结果
        log.info("[入库完成] kbId={} docId={} 入库 {} 个 chunk", kbId, docId, chunks.size());
        return chunks.size();
    }

    /**
     * 根据文档ID删除某个文档的所有 chunk（文档被删除时调用）
     * <p>
     * 注意：Spring AI 的 VectorStore 接口只支持按 Document ID 删除。
     * 所以入库时要记录每个 chunk 的 Spring AI Document ID，存入 MySQL。
     *
     * @param docId 文档ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteByDocId(Long docId) {
        LambdaQueryWrapper<DocumentChunk> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DocumentChunk::getDocId, docId);

        List<DocumentChunk> chunks = documentChunkMapper.selectList(wrapper);
        if (chunks != null && !chunks.isEmpty()) {
            List<String> springAiDocIds = chunks.stream()
                    .map(DocumentChunk::getSpringAiDocId)
                    .toList();

            if (!springAiDocIds.isEmpty()) {
                try {
                    vectorStore.delete(springAiDocIds);
                    log.info("[向量数据库删除] docId={} 删除 {} 个向量", docId, springAiDocIds.size());
                } catch (Exception e) {
                    log.error("[Redis向量删除失败] docId={} error={}", docId, e.getMessage());
                    throw new RuntimeException("Redis向量删除失败: " + e.getMessage(), e);
                }
            }
        }
        int deletedCount = documentChunkMapper.delete(wrapper);
        log.info("[MySQL切片删除] docId={} 删除 {} 条记录", docId, deletedCount);
    }
}