package com.almaeng.service;

import com.almaeng.client.AiClient;
import org.springframework.beans.factory.ObjectProvider;
import com.almaeng.dto.QuizAttemptRequest;
import com.almaeng.dto.QuizAttemptResponse;
import com.almaeng.dto.QuizQuestionResponse;
import com.almaeng.repository.QuizRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class QuizService {

    private final QuizRepository quizRepository;

    private final ObjectProvider<AiClient> aiClientProvider;

    public QuizService(QuizRepository quizRepository, ObjectProvider<AiClient> aiClientProvider) {
        this.quizRepository = quizRepository;
        this.aiClientProvider = aiClientProvider;
    }

    public List<QuizQuestionResponse> getQuizzes(long nodeId) {
        validateId(nodeId, "노드");
        List<QuizQuestionResponse> questions = quizRepository.findByNodeId(nodeId);
        if (!questions.isEmpty()) return questions;
        return generateMissingQuiz(nodeId);
    }

    private synchronized List<QuizQuestionResponse> generateMissingQuiz(long nodeId) {
        List<QuizQuestionResponse> existing = quizRepository.findByNodeId(nodeId);
        if (!existing.isEmpty()) return existing;
        AiClient aiClient = aiClientProvider.getIfAvailable();
        if (aiClient == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "퀴즈 생성을 위한 AI 설정이 필요합니다.");
        }
        QuizRepository.QuizNode node = quizRepository.findQuizNode(nodeId);
        AiClient.QuizDraft draft = aiClient.generateQuiz(node.concept(), node.description());
        quizRepository.saveGeneratedQuiz(nodeId, draft);
        return quizRepository.findByNodeId(nodeId);
    }

    public QuizAttemptResponse submitAnswer(
            long questionId,
            QuizAttemptRequest request
    ) {
        validateId(questionId, "문제");

        if (request == null || request.selectedOptionId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "선택한 답안 ID가 필요합니다."
            );
        }

        validateId(request.selectedOptionId(), "선택지");

        return quizRepository.submit(
                questionId,
                request.selectedOptionId()
        );
    }

    private void validateId(long id, String type) {
        if (id <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    type + " ID는 양수여야 합니다."
            );
        }
    }
}
