CREATE TABLE quiz_attempts (
    attempt_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    quiz_id BIGINT NOT NULL,
    selected_option_id BIGINT NOT NULL, 
    is_correct BOOLEAN NOT NULL,
    attempted_at DATETIME DEFAULT CURRENT_TIMESTAMP,

    FOREIGN KEY (quiz_id)
        REFERENCES quiz_questions(quiz_id)
        ON DELETE CASCADE,

    FOREIGN KEY (quiz_id, selected_option_id)
        REFERENCES quiz_options(quiz_id, option_id)
        ON DELETE CASCADE
) ENGINE=InnoDB;
