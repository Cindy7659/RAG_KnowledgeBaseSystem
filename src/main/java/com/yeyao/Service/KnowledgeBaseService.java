package com.yeyao.Service;

import com.yeyao.Entity.KnowledgeBase;
import org.springframework.http.ResponseEntity;

import java.util.List;

public interface KnowledgeBaseService {

    ResponseEntity<List<KnowledgeBase>> listAll();

    ResponseEntity<String> add(KnowledgeBase knowledgeBase);

    ResponseEntity<String> update(KnowledgeBase knowledgeBase);

    ResponseEntity<String> delete(Long id);
}
