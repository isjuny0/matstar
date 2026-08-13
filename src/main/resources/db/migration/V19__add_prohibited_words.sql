CREATE TABLE prohibited_words (
    id BIGSERIAL PRIMARY KEY,
    word VARCHAR(100) NOT NULL,
    normalized_word VARCHAR(100) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_prohibited_words_normalized_word UNIQUE (normalized_word)
);

INSERT INTO prohibited_words (word, normalized_word) VALUES
    ('시발', '시발'),
    ('씨발', '씨발'),
    ('병신', '병신'),
    ('개새끼', '개새끼'),
    ('좆', '좆'),
    ('ㅅㅂ', 'ㅅㅂ'),
    ('ㅂㅅ', 'ㅂㅅ');
