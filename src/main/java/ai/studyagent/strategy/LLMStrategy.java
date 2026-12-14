package ai.studyagent.strategy;

import java.util.List;

public interface LLMStrategy {
    String generateResponse(String prompt, List<String> contextChunks) throws Exception;

    default String generateResponse(String prompt, List<String> contextChunks, String systemPrompt) throws Exception {
        return generateResponse(systemPrompt + "\n\n" + prompt, contextChunks);
    }
}
