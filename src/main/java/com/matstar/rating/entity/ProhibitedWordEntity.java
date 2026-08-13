package com.matstar.rating.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(
        name = "prohibited_words",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_prohibited_words_normalized_word",
                        columnNames = "normalized_word"
                )
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProhibitedWordEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String word;

    @Column(name = "normalized_word", nullable = false, length = 100)
    private String normalizedWord;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ProhibitedWordEntity(String word, String normalizedWord) {
        this.word = word;
        this.normalizedWord = normalizedWord;
        this.active = true;
    }

    public void update(String word, String normalizedWord, Boolean active) {
        if (word != null) {
            this.word = word;
            this.normalizedWord = normalizedWord;
        }
        if (active != null) {
            this.active = active;
        }
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }
}
