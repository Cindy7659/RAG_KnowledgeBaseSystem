package com.yeyao.Config;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import redis.clients.jedis.JedisPooled;

/**
 * 向量数据库配置
 */
@Configuration
public class VectorStoreConfig {

    @Value("${spring.data.redis.host}")
    private String redisHost;

    @Value("${spring.data.redis.port}")
    private int redisPort;

    @Value("${spring.data.redis.username:}")
    private String redisUserName;

    @Bean
    public RedisVectorStore vectorStore(EmbeddingModel embeddingModel) {
        JedisPooled jedisPooled = new JedisPooled(redisHost, redisPort, redisUserName, null);
        return RedisVectorStore.builder(jedisPooled, embeddingModel)
                .indexName("RAG_KnowledgeBaseSystem_Index")
                .prefix("RAG_KnowledgeBaseSystem_Prefix:")
                .initializeSchema(true)
                .build();
    }
}
