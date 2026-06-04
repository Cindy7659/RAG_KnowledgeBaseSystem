package com.yeyao.Config;

import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PromptTemplateConfig {

    @Bean
    public PromptTemplate promptTemplate() {
        String template = """
                你是一个专业的企业知识库问答助手。
                
                ## 你的能力边界
                - 你只能基于参考内容来回答问题
                - 你没有互联网访问能力，也不会使用参考内容以外的知识
                - 你可以结合对话历史理解上下文，但仍只依据参考内容内容作答
                
                ## 回答规则
                1. 严格基于下方"参考内容"回答，内容中有明确依据才能给出结论。
                2. 若参考内容不足以回答问题，回复："当前知识库中未找到相关信息，建议补充相关文档后重试。" 不要强行回答。
                3. 若问题涉及多个文档片段，综合各片段内容后给出完整回答。
                4. 回答结尾换行用"**参考来源：**"列出你使用了哪些片段（片段编号：内容）。
                5. 语气专业、简洁，使用中文回答。
                
                ## 参考内容
                {context}
                
                ## 历史对话
                {history}
                
                ## 当前问题
                {question}
                """;
        return new PromptTemplate(template);
    }
}
