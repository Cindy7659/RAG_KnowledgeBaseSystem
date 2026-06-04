package com.yeyao.Controller;

import com.yeyao.Advisor.ChatPersistenceAdvisor;
import com.yeyao.Entity.ChatSession;
import com.yeyao.Entity.User;
import com.yeyao.Mapper.ChatMessageMapper;
import com.yeyao.Mapper.DocumentChunkMapper;
import com.yeyao.Mapper.DocumentMapper;
import com.yeyao.Service.ChatSessionService;
import com.yeyao.Tools.UserHolder;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/chatClient")
public class ChatClientController {

    private final ChatClient chatClient;

    private final PromptTemplate promptTemplate;

    private final ChatSessionService sessionService;

    public ChatClientController(VectorStore vectorStore,
                                ChatClient.Builder chatClientBuilder,
                                ToolCallbackProvider toolCallbackProvider,
                                PromptTemplate promptTemplate,
                                ChatSessionService sessionService,
                                ChatMessageMapper messageMapper,
                                DocumentChunkMapper documentChunkMapper,
                                DocumentMapper documentMapper) {
        // 向量检索增强器 —— 负责 RAG 检索 + 填充 {context}
        VectorStoreDocumentRetriever retriever = VectorStoreDocumentRetriever.builder()
                .vectorStore(vectorStore)
                .topK(5)
                .similarityThreshold(0.7)
                .build();
        RetrievalAugmentationAdvisor ragAdvisor = RetrievalAugmentationAdvisor.builder()
                .documentRetriever(retriever)
                .build();
        // 自定义持久化增强器 —— 负责历史注入 + 数据库持久化 + 调试日志
        ChatPersistenceAdvisor persistenceAdvisor = new ChatPersistenceAdvisor(
                sessionService, messageMapper, documentChunkMapper, documentMapper, 100);
        // 提示词模板
        this.promptTemplate = promptTemplate;
        this.sessionService = sessionService;
        // 创建 ChatClient
        this.chatClient = chatClientBuilder
                .defaultAdvisors(ragAdvisor, persistenceAdvisor)
                .defaultToolCallbacks(toolCallbackProvider.getToolCallbacks())
                .build();
    }

    /**
     * 对话接口（SSE 流式响应）。
     *
     * @param question  用户问题
     * @param kbId      知识库 ID（必填）
     * @param sessionId 会话 ID（可选，不填则自动创建新会话）
     */
    @GetMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chat(@RequestParam String question,
                             @RequestParam Long kbId,
                             @RequestParam(required = false) Long sessionId) {
        // 在请求线程上捕获用户信息，避免响应式线程切换后 ThreadLocal 丢失
        User user = UserHolder.getUser();
        Long userId = user != null ? user.getId() : null;

        // 如果前端未传 sessionId，则自动创建新会话（在流开始前完成，以便返回给前端）
        if (sessionId == null && userId != null) {
            ChatSession session = sessionService.getOrCreate(userId, kbId, null, question);
            sessionId = session.getId();
        }
        final Long resolvedSessionId = sessionId;

        Flux<String> contentStream = chatClient.prompt()
                // 直接使用原始模板作为系统消息
                .system(promptTemplate.getTemplate())
                .user(question)
                .advisors(spec -> {
                    spec.param(ChatPersistenceAdvisor.KB_ID_KEY, kbId);
                    spec.param(ChatPersistenceAdvisor.QUESTION_KEY, question);
                    // 通过 AdvisorSpec.param 传递参数，进行sessionId共享
                    if (resolvedSessionId != null) {
                        spec.param(ChatPersistenceAdvisor.SESSION_ID_KEY, resolvedSessionId);
                    }
                    if (userId != null) {
                        spec.param(ChatPersistenceAdvisor.USER_ID_KEY, userId);
                    }
                })
                .stream()
                .content();

        // 将 sessionId 作为 SSE 首条元数据事件返回给前端
        if (resolvedSessionId != null) {
            Flux<String> sessionEvent = Flux.just(
                    "{\"type\":\"session\",\"sessionId\":" + resolvedSessionId + "}"
            );
            return Flux.concat(sessionEvent, contentStream);
        }
        return contentStream;
    }
}
