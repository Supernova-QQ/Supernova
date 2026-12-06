package com.hanshin.supernova.answer.domain;

import com.hanshin.supernova.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
// 질문 하나에 AI 댓글은 하나만 존재한다. 같은 이벤트가 중복 처리돼도 두 번 저장되지 않도록 DB 에서 보장한다.
@Table(uniqueConstraints = @UniqueConstraint(name = "uk_ai_comment_question_id", columnNames = "question_id"))
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiComment extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ai_comment", columnDefinition = "TEXT")
    private String aiComment;

    @Column(name = "question_id")
    private Long questionId;

    @Column(name = "user_id")
    private Long userId;

    public void update(String aiComment) {
        this.aiComment = aiComment;
    }
}
