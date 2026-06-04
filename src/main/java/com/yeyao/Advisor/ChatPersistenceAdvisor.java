package com.yeyao.Advisor;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yeyao.Entity.ChatMessage;
import com.yeyao.Entity.ChatSession;
import com.yeyao.Entity.DocumentChunk;
import com.yeyao.Mapper.ChatMessageMapper;
import com.yeyao.Mapper.DocumentChunkMapper;
import com.yeyao.Mapper.DocumentMapper;
import com.yeyao.Service.ChatSessionService;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.*;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
public class ChatPersistenceAdvisor implements BaseAdvisor {

    public static final String KB_ID_KEY = "persistence_kb_id";
    public static final String SESSION_ID_KEY = "persistence_session_id";
    public static final String USER_ID_KEY = "persistence_user_id";
    public static final String QUESTION_KEY = "persistence_question";

    // 最大历史消息数
    private static final int MAX_HISTORY_MESSAGES = 20;

    private final ChatSessionService sessionService;
    private final ChatMessageMapper messageMapper;
    private final DocumentChunkMapper documentChunkMapper;
    private final DocumentMapper documentMapper;
    private final ObjectMapper objectMapper;

    private final int order;

    public ChatPersistenceAdvisor(ChatSessionService sessionService,
                                  ChatMessageMapper messageMapper,
                                  DocumentChunkMapper documentChunkMapper,
                                  DocumentMapper documentMapper,
                                  int order) {
        this.sessionService = sessionService;
        this.messageMapper = messageMapper;
        this.documentChunkMapper = documentChunkMapper;
        this.documentMapper = documentMapper;
        this.objectMapper = new ObjectMapper();
        this.order = order;
    }

    /**
     * 作用：负责注入历史消息</br>
     * 1.首先在上下文中获取参数（sessionId，kbId，userId，question），并获取或创建会话。</br>
     * 2.获取并创建会话之后，获取该会话最近的20条历史消息，并将其转换为 spring ai的消息</br>
     * 3.将当前用户消息保存到数据库<br/>
     * 4.重构提示词，将历史消息注入提示词中，放在最后一条系统指令之后，但在当前用户问题之前<br/>
     * 5.将已解决的会话信息存储在上下文中，以便在 after（） 中使用
     */
    @Override
    public @NonNull ChatClientRequest before(ChatClientRequest request, @NonNull AdvisorChain chain) {
        Map<String, Object> ctx = request.context();
        System.out.println("before的request.context():" + ctx);

        // 1. 从上下文中提取参数（通过 AdvisorSpec.param 传递）
        Long sessionId = getLongParam(ctx, SESSION_ID_KEY);
        Long kbId = getLongParam(ctx, KB_ID_KEY);
        Long userId = getLongParam(ctx, USER_ID_KEY);
        System.out.println("从ctx中获取的参数--> sessionId:" + sessionId + " kbId:" + kbId + " userId:" + userId);
        if (userId == null) {
            throw new IllegalStateException("userId为空！！！");
        }

        // 2. 从上下文获取原始问题（由 Controller 传入，避免从 Prompt 中错误提取）
        String question = (String) ctx.getOrDefault(QUESTION_KEY, "");
        System.out.println("从ctx中获取的参数--> question:" + question);

        // 3. 获取或创建会话
        ChatSession session = sessionService.getOrCreate(userId, kbId, sessionId, question);

        // 4. 根据会话ID查询最后 MAX_HISTORY_MESSAGES (20) 条消息
        List<ChatMessage> historyMessages = messageMapper.selectLastNBySessionId(
                session.getId(), MAX_HISTORY_MESSAGES);
        System.out.println("before的historyMessages:" + historyMessages);
        // 转换为 Spring AI消息
        List<Message> historyAiMessages = convertToSpringAiMessages(historyMessages);
        System.out.println("before的historyAiMessages:" + historyAiMessages);

        // 5. 将当前用户消息保存到数据库
        ChatMessage userMsg = new ChatMessage();
        userMsg.setSessionId(session.getId());
        userMsg.setRole("user");
        userMsg.setContent(question);
        userMsg.setCreateTime(LocalDateTime.now());
        messageMapper.insert(userMsg);

        // 6. 重构 prompt: system + history + current user message
        List<Message> instructions = new ArrayList<>(request.prompt().getInstructions());
        // 替换系统消息中{history}占位符为""
        for (int i = 0; i < instructions.size(); i++) {
            Message msg = instructions.get(i);
            if (msg.getMessageType() == MessageType.SYSTEM) {
                instructions.set(i, new SystemMessage(
                                msg.getText().replace("{history}", "")
                        )
                );
            }
        }
        // 找到插入点 (after last system message)
        int insertIdx = 0;
        for (int i = 0; i < instructions.size(); i++) {
            if (instructions.get(i).getMessageType() == MessageType.SYSTEM) {
                insertIdx = i + 1;
            }
        }
        // 插入历史消息到最后一个系统消息之后
        instructions.addAll(insertIdx, historyAiMessages);
        Prompt newPrompt = new Prompt(instructions);
        System.out.println("before的newPrompt:" + newPrompt);
        // 7. 将已解决的会话信息存储在上下文中，以便在 after（） 中使用
        ctx.put(SESSION_ID_KEY, session.getId());
        ctx.put(KB_ID_KEY, kbId);
        ctx.put("_user_message_id", userMsg.getId());
        ctx.put("_last_question", question);
        // 8. 返回新的 Prompt
        return ChatClientRequest.builder()
                .prompt(newPrompt)
                .context(ctx)
                .build();
    }

    /**
     * 作用：将assistant响应的内容存储到数据库</br>
     * 1.从上下文中获取参数sessionId</br>
     * 2.提取 assistant响应的内容</br>
     * 3.从上下文中通过 RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT参数提取检索到的文档</br>
     * 4.将文档列表转换为 JSON ----- source_info</br>
     * 5.保存 assistant message到数据库</br>
     * 6.更新session time，输出调试信息，返回结果
     */
    @Override
    public @NonNull ChatClientResponse after(ChatClientResponse response, @NonNull AdvisorChain chain) {
        Map<String, Object> ctx = response.context();
        System.out.println("after的request.context():" + ctx);

        // 1.从上下文中获取参数sessionId
        Long sessionId = getLongParam(ctx, SESSION_ID_KEY);
        System.out.println("after的sessionId:" + sessionId);
        // 2.提取 assistant响应的内容
        String assistantContent = null;
        if (response.chatResponse() != null) {
            Generation result = response.chatResponse().getResult();
            assistantContent = result.getOutput().getText();
        }
        System.out.println("after的assistantContent响应的内容:" + assistantContent);
        if (assistantContent == null || assistantContent.isBlank()) {
            return response;
        }
        // 3.从上下文中通过 RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT参数提取检索到的文档
        List<Document> retrievedDocs = extractDocuments(ctx);
        System.out.println("after的上下文检索到的文档:" + retrievedDocs);
        // 4.将文档列表转换为 JSON ----- source_info
        String sourceInfoJson = buildSourceInfoJson(retrievedDocs);
        System.out.println("after的检索到的文档转换为 JSON:" + sourceInfoJson);
        // 5.保存 assistant message到数据库
        ChatMessage assistantMsg = new ChatMessage();
        assistantMsg.setSessionId(sessionId);
        assistantMsg.setRole("assistant");
        assistantMsg.setContent(assistantContent);
        assistantMsg.setSourceInfo(sourceInfoJson);
        assistantMsg.setCreateTime(LocalDateTime.now());
        messageMapper.insert(assistantMsg);
        // 6.Update session time
        sessionService.updateTime(sessionId);
        // 调试信息
        logDebugInfo(sessionId, ctx, assistantContent, retrievedDocs);
        return response;
    }

    /**
     * 处理流式（Streaming）聊天响应，并在流结束后持久化保存对话数据。
     *
     * @param request 请求
     * @param chain   链
     */
    @Override
    public @NonNull Flux<ChatClientResponse> adviseStream(@NonNull ChatClientRequest request, @NonNull StreamAdvisorChain chain) {
        // 调用 before() 方法处理流式请求前的准备工作
        ChatClientRequest processed = before(request, chain);

        StringBuilder fullContent = new StringBuilder();
        AtomicReference<List<Document>> capturedDocs = new AtomicReference<>();

        return chain.nextStream(processed)
                // .doOnNext：在流式响应的每个数据块到达时触发
                .doOnNext(chunk -> {
                    // 只捕获一次 RAG 检索到的参考文档（因为文档信息通常在第一个 chunk 中就可用）
                    if (capturedDocs.get() == null) {
                        capturedDocs.set(extractDocuments(chunk.context()));
                    }
                    // 将流式的文本片段逐步拼接到 fullContent 中，形成完整的 AI 回复
                    if (chunk.chatResponse() != null) {
                        Generation result = chunk.chatResponse().getResult();
                        String text = result.getOutput().getText();
                        if (text != null) {
                            fullContent.append(text);
                        }
                    }
                })
                .doOnComplete(() -> {
                    Map<String, Object> ctx = processed.context();
                    Long sessionId = getLongParam(ctx, SESSION_ID_KEY);
                    String assistantContent = fullContent.toString();
                    if (assistantContent.isBlank()) {
                        return;
                    }
                    List<Document> retrievedDocs = capturedDocs.get();
                    // 构建来源信息的JSON
                    String sourceInfoJson = buildSourceInfoJson(retrievedDocs);
                    // 保存 assistant message到数据库
                    ChatMessage assistantMsg = new ChatMessage();
                    assistantMsg.setSessionId(sessionId);
                    assistantMsg.setRole("assistant");
                    assistantMsg.setContent(assistantContent);
                    assistantMsg.setSourceInfo(sourceInfoJson);
                    assistantMsg.setCreateTime(LocalDateTime.now());
                    messageMapper.insert(assistantMsg);
                    // 更新会话的最后活动时间
                    sessionService.updateTime(sessionId);
                    // 调试信息
                    logDebugInfo(sessionId, ctx, assistantContent, retrievedDocs);
                });
    }

    // ------------------------------------------------------------------------------------------------

    // 从上下文中提取检索到的文档
    @SuppressWarnings("unchecked")
    private List<Document> extractDocuments(Map<String, Object> ctx) {
        Object docs = ctx.get(RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT);
        if (docs instanceof List) {
            return (List<Document>) docs;
        }
        return List.of();
    }

    // 将数据库中的消息转换成 Spring AI 的消息
    private List<Message> convertToSpringAiMessages(List<ChatMessage> dbMessages) {
        List<Message> result = new ArrayList<>();
        for (ChatMessage cm : dbMessages) {
            if ("user".equals(cm.getRole())) {
                result.add(new UserMessage(cm.getContent()));
            } else if ("assistant".equals(cm.getRole())) {
                result.add(new AssistantMessage(cm.getContent()));
            }
        }
        return result;
    }

    /**
     * 从 MySQL 补全文档的元数据。
     * RedisVectorStore 检索时只返回 distance/vector_score，不返回自定义元数据，
     * 所以需要根据 springAiDocId 反查 kb_document_chunk 和 kb_document 表。
     */
    private void enrichDocumentsWithMetadata(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return;
        }
        // 批量查询所有文档的 springAiDocId
        List<String> springAiDocIds = documents.stream()
                .map(Document::getId)
                .toList();
        List<DocumentChunk> chunks = documentChunkMapper.selectList(
                new LambdaQueryWrapper<DocumentChunk>()
                        .in(DocumentChunk::getSpringAiDocId, springAiDocIds));
        // 构建 springAiDocId -> DocumentChunk 的映射
        Map<String, DocumentChunk> chunkMap = new LinkedHashMap<>();
        for (DocumentChunk chunk : chunks) {
            chunkMap.put(chunk.getSpringAiDocId(), chunk);
        }
        // 批量查询业务文档，获取文件名
        List<Long> docIds = chunks.stream()
                .map(DocumentChunk::getDocId)
                .distinct()
                .toList();
        Map<Long, String> fileNameMap = new LinkedHashMap<>();
        if (!docIds.isEmpty()) {
            List<com.yeyao.Entity.Document> bizDocs = documentMapper.selectBatchIds(docIds);
            for (com.yeyao.Entity.Document bizDoc : bizDocs) {
                fileNameMap.put(bizDoc.getId(), bizDoc.getFileName());
            }
        }
        // 将元数据回填到 Spring AI Document 中
        for (Document doc : documents) {
            DocumentChunk chunk = chunkMap.get(doc.getId());
            if (chunk != null) {
                doc.getMetadata().put("doc_id", String.valueOf(chunk.getDocId()));
                doc.getMetadata().put("chunk_index", chunk.getChunkIndex());
                String fileName = fileNameMap.getOrDefault(chunk.getDocId(), "unknown");
                doc.getMetadata().put("file_name", fileName);
            }
        }
    }

    /**
     * 将文档列表转换为 JSON
     *
     * @param documents 文档列表
     */
    private String buildSourceInfoJson(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return null;
        }
        // 先通过 MySQL 补全元数据（RedisVectorStore 检索时不返回自定义元数据）
        enrichDocumentsWithMetadata(documents);
        List<Map<String, Object>> sourceList = new ArrayList<>();
        for (Document doc : documents) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("docId", doc.getMetadata().getOrDefault("doc_id", "unknown"));
            item.put("fileName", doc.getMetadata().getOrDefault("file_name", "unknown"));
            item.put("chunkIndex", doc.getMetadata().getOrDefault("chunk_index", -1));
            Object score = doc.getMetadata().getOrDefault("score",
                    doc.getMetadata().getOrDefault("distance", 0.0));
            item.put("score", score);
            sourceList.add(item);
        }
        try {
            return objectMapper.writeValueAsString(sourceList);
        } catch (JsonProcessingException e) {
            log.warn("序列化失败 source_info: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 用于输出调试信息
     *
     * @param sessionId        会话 ID
     * @param ctx              上下文
     * @param assistantContent assistant响应的内容
     * @param documents        检索到的文档
     */
    private void logDebugInfo(Long sessionId, Map<String, Object> ctx,
                              String assistantContent, List<Document> documents) {
        Long kbId = getLongParam(ctx, KB_ID_KEY);
        String question = (String) ctx.getOrDefault("_last_question", "");

        System.out.println("==========调试信息==========");
        System.out.println("sessionId: " + sessionId + "  kbId:" + kbId);
        if (!question.isBlank()) {
            String str = (question.length() > 100) ? question.substring(0, 100) + "..." : question;
            System.out.println("question: " + str);
        }
        System.out.println("响应的内容: " + assistantContent);
        System.out.println("检索到的文档大小: " + documents.size());
        for (int i = 0; i < documents.size(); i++) {
            Document doc = documents.get(i);
            String content = doc.getText();
            String preview = (content != null && content.length() > 100)
                    ? content.substring(0, 100).replace("\n", " ") + "..."
                    : (content != null ? content.replace("\n", " ") : "");
            System.out.println("  [" + (i + 1) + "/" + documents.size() + "] docId="
                    + doc.getMetadata().getOrDefault("doc_id", "?")
                    + ", fileName=" + doc.getMetadata().getOrDefault("file_name", "?")
                    + ", score=" + doc.getMetadata().getOrDefault("score",
                    doc.getMetadata().getOrDefault("distance", "?"))
                    + ", preview=" + preview);
        }
        System.out.println("==========调试信息==========");
    }

    // 从ctx中获取参数
    private Long getLongParam(Map<String, Object> ctx, String key) {
        Object val = ctx.get(key);
        if (val == null) return null;
        if (val instanceof Long l) return l;
        if (val instanceof Number n) return n.longValue();
        return Long.valueOf(val.toString());
    }

    @Override
    public int getOrder() {
        return this.order;
    }
}
