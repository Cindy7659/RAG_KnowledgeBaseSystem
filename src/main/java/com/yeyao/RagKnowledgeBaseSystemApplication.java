package com.yeyao;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.yeyao.Mapper")
public class RagKnowledgeBaseSystemApplication {

    public static void main(String[] args) {
        SpringApplication.run(RagKnowledgeBaseSystemApplication.class, args);
    }

}
