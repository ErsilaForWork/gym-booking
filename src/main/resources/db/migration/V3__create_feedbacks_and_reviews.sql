CREATE TABLE training_feedbacks (
    id BIGSERIAL PRIMARY KEY,
    training_id BIGINT NOT NULL REFERENCES trainings(id) ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    positive_text TEXT CHECK (char_length(positive_text) <= 2000),
    improvement_text TEXT CHECK (char_length(improvement_text) <= 2000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_training_feedbacks_training_student UNIQUE (training_id, student_id)
);

CREATE INDEX idx_training_feedbacks_training_created
    ON training_feedbacks(training_id, created_at DESC, id DESC);
CREATE INDEX idx_training_feedbacks_student_id ON training_feedbacks(student_id);

CREATE TABLE trainer_reviews (
    id BIGSERIAL PRIMARY KEY,
    trainer_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    text TEXT NOT NULL CHECK (
        char_length(text) <= 2000
        -- Match Java String.strip() whitespace, including the Unicode separators it strips.
        AND btrim(text, U&'\0009\000A\000B\000C\000D\001C\001D\001E\001F\0020\1680\2000\2001\2002\2003\2004\2005\2006\2008\2009\200A\2028\2029\205F\3000') <> ''
    ),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_trainer_reviews_trainer_student UNIQUE (trainer_id, student_id),
    CHECK (trainer_id <> student_id)
);

CREATE INDEX idx_trainer_reviews_trainer_created
    ON trainer_reviews(trainer_id, created_at DESC, id DESC);
CREATE INDEX idx_trainer_reviews_student_id ON trainer_reviews(student_id);
