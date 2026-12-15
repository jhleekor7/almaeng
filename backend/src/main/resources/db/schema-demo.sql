-- Local H2 schema for the demo profile.
-- Kept structurally aligned with db/schema.sql and the JDBC repositories.
-- This file is intentionally additive and does not drop existing local data.

CREATE TABLE IF NOT EXISTS knowledge_maps (
    map_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    source_text CLOB NOT NULL,
    requested_node_count SMALLINT NOT NULL DEFAULT 5,
    generation_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS map_nodes (
    node_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    map_id BIGINT NOT NULL,
    concept_name VARCHAR(200) NOT NULL,
    description CLOB,
    learning_status VARCHAR(20) NOT NULL DEFAULT 'UNCHECKED',
    display_order SMALLINT NOT NULL DEFAULT 0,
    position_x DECIMAL(8,2),
    position_y DECIMAL(8,2),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_map_node_name UNIQUE (map_id, concept_name),
    CONSTRAINT fk_nodes_map FOREIGN KEY (map_id)
        REFERENCES knowledge_maps(map_id) ON DELETE CASCADE,
    CONSTRAINT chk_node_positions CHECK (
        (position_x IS NULL AND position_y IS NULL)
        OR (position_x IS NOT NULL AND position_y IS NOT NULL)
    )
);

CREATE TABLE IF NOT EXISTS map_edges (
    edge_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    map_id BIGINT NOT NULL,
    source_node_id BIGINT NOT NULL,
    target_node_id BIGINT NOT NULL,
    relationship_label VARCHAR(120),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_edge_direction UNIQUE (source_node_id, target_node_id),
    CONSTRAINT fk_edges_map FOREIGN KEY (map_id)
        REFERENCES knowledge_maps(map_id) ON DELETE CASCADE,
    CONSTRAINT fk_edges_source_node FOREIGN KEY (source_node_id)
        REFERENCES map_nodes(node_id) ON DELETE CASCADE,
    CONSTRAINT fk_edges_target_node FOREIGN KEY (target_node_id)
        REFERENCES map_nodes(node_id) ON DELETE CASCADE,
    CONSTRAINT chk_edge_not_self CHECK (source_node_id <> target_node_id)
);

CREATE TABLE IF NOT EXISTS quiz_questions (
    question_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    node_id BIGINT NOT NULL,
    question_text CLOB NOT NULL,
    explanation CLOB,
    difficulty VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    display_order SMALLINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_questions_node FOREIGN KEY (node_id)
        REFERENCES map_nodes(node_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS quiz_options (
    option_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    question_id BIGINT NOT NULL,
    option_text VARCHAR(1000) NOT NULL,
    is_correct BOOLEAN NOT NULL DEFAULT FALSE,
    display_order SMALLINT NOT NULL,
    CONSTRAINT uq_question_option_order UNIQUE (question_id, display_order),
    CONSTRAINT fk_options_question FOREIGN KEY (question_id)
        REFERENCES quiz_questions(question_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS quiz_attempts (
    attempt_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    question_id BIGINT NOT NULL,
    selected_option_id BIGINT NOT NULL,
    is_correct BOOLEAN NOT NULL,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_attempts_question FOREIGN KEY (question_id)
        REFERENCES quiz_questions(question_id) ON DELETE CASCADE,
    CONSTRAINT fk_attempts_selected_option FOREIGN KEY (selected_option_id)
        REFERENCES quiz_options(option_id) ON DELETE CASCADE
);
