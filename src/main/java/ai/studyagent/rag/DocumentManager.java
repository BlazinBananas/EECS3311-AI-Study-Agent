package ai.studyagent.rag;

import ai.studyagent.domain.DocumentChunk;
import ai.studyagent.domain.IngestionResult;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashMap;
import java.util.stream.Collectors;

public class DocumentManager {
    private static final Set<String> QUERY_STOP_WORDS = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "by", "for", "from", "in", "into", "is",
            "it", "of", "on", "or", "that", "the", "this", "to", "using", "with", "only", "loaded",
            "explain", "describe", "what", "how", "why", "please", "course", "notes", "under", "word", "words");
    private final Map<String, List<DocumentChunk>> subjectStore = new HashMap<>();
    private final Map<String, Set<String>> subjectFilesMap = new HashMap<>();

    public IngestionResult ingestFolder(String subjectId, String directoryPath) {
        List<String> imported = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        int chunksAdded = 0;

        File dir = new File(directoryPath);
        if (!dir.exists() || !dir.isDirectory()) {
            skipped.add(directoryPath + " (Invalid directory)");
            return new IngestionResult(imported, skipped, 0);
        }

        File[] files = dir.listFiles();
        if (files == null) {
            return new IngestionResult(imported, skipped, 0);
        }

        subjectStore.putIfAbsent(subjectId, new ArrayList<>());
        subjectFilesMap.putIfAbsent(subjectId, new LinkedHashSet<>());

        for (File file : files) {
            if (file.isDirectory())
                continue;
            if (subjectFilesMap.get(subjectId).contains(file.getName())) {
                imported.add(file.getName());
                continue;
            }
            String name = file.getName().toLowerCase();
            try {
                String rawText;
                if (name.endsWith(".txt") || name.endsWith(".md")) {
                    rawText = Files.readString(file.toPath());
                } else if (name.endsWith(".pdf")) {
                    try (PDDocument pdf = PDDocument.load(file)) {
                        if (pdf.isEncrypted()) {
                            throw new IllegalStateException("Encrypted PDF");
                        }
                        rawText = new PDFTextStripper().getText(pdf);
                    }
                } else {
                    skipped.add(file.getName() + " (Unsupported format)");
                    continue;
                }

                List<String> chunks = splitIntoChunks(rawText);
                for (String chunk : chunks) {
                    subjectStore.get(subjectId).add(new DocumentChunk(file.getName(), subjectId, chunk, 0.0));
                    chunksAdded++;
                }
                imported.add(file.getName());
                subjectFilesMap.get(subjectId).add(file.getName());
            } catch (Exception e) {
                skipped.add(file.getName() + " (" + e.getMessage() + ")");
            }
        }
        return new IngestionResult(imported, skipped, chunksAdded);
    }

    public List<DocumentChunk> retrieveRelevantChunks(String subjectId, String query, int topK) {
        return retrieveRelevantChunks(subjectId, query, topK, null);
    }

    public List<DocumentChunk> retrieveRelevantChunks(String subjectId, String query, int topK,
            Set<String> allowedFiles) {
        List<DocumentChunk> chunks = subjectStore.getOrDefault(subjectId, new ArrayList<>());
        List<DocumentChunk> scored = new ArrayList<>();
        Map<String, Integer> documentFrequency = new HashMap<>();
        for (DocumentChunk chunk : chunks) {
            if (allowedFiles == null || allowedFiles.contains(chunk.getSourceFileName())) {
                for (String token : tokenize(chunk.getText())) {
                    documentFrequency.merge(token, 1, Integer::sum);
                }
            }
        }

        for (DocumentChunk chunk : chunks) {
            if (allowedFiles != null && !allowedFiles.contains(chunk.getSourceFileName())) {
                continue;
            }
            double score = computeKeywordOverlapSimilarity(query, chunk.getText(), documentFrequency, chunks.size());
            scored.add(new DocumentChunk(chunk.getSourceFileName(), subjectId, chunk.getText(), score));
        }

        return scored.stream()
                .sorted(Comparator.comparingDouble(DocumentChunk::getSimilarityScore).reversed())
                .limit(topK)
                .collect(Collectors.toList());
    }

    public boolean hasDocuments(String subjectId) {
        return subjectStore.containsKey(subjectId) && !subjectStore.get(subjectId).isEmpty();
    }

    public List<String> getSubjectSourceFiles(String subjectId) {
        return new ArrayList<>(subjectFilesMap.getOrDefault(subjectId, Collections.emptySet()));
    }

    public Map<String, List<DocumentChunk>> getSubjectStore() {
        return subjectStore;
    }

    public void restoreSubjectChunks(String subjectId, List<DocumentChunk> chunks) {
        if (chunks == null || chunks.isEmpty())
            return;
        subjectStore.put(subjectId, new ArrayList<>(chunks));
        subjectFilesMap.putIfAbsent(subjectId, new LinkedHashSet<>());
        for (DocumentChunk c : chunks) {
            subjectFilesMap.get(subjectId).add(c.getSourceFileName());
        }
    }

    private List<String> splitIntoChunks(String text) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank())
            return result;
        String[] paragraphs = text.split("\\r?\\n\\r?\\n");
        for (String p : paragraphs) {
            String trimmed = p.trim();
            if (trimmed.isEmpty()) continue;
            result.add(trimmed);
        }
        return result;
    }

    private double computeKeywordOverlapSimilarity(String query, String chunkText,
            Map<String, Integer> documentFrequency, int corpusSize) {
        if (query == null || query.isBlank() || chunkText == null || chunkText.isBlank())
            return 0.0;
        Set<String> queryTokens = tokenize(query);
        Set<String> chunkTokens = tokenize(chunkText);
        if (queryTokens.isEmpty()) return 0.0;
        double totalWeight = 0.0;
        double matchedWeight = 0.0;
        for (String token : queryTokens) {
            double weight = 1.0 + Math.log((corpusSize + 1.0) / (documentFrequency.getOrDefault(token, 0) + 1.0));
            totalWeight += weight;
            if (chunkTokens.contains(token)) matchedWeight += weight;
        }
        return totalWeight == 0.0 ? 0.0 : matchedWeight / totalWeight;
    }

    private Set<String> tokenize(String text) {
        Set<String> tokens = new HashSet<>();
        for (String token : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (!token.isBlank() && !QUERY_STOP_WORDS.contains(token) && !token.chars().allMatch(Character::isDigit))
                tokens.add(token);
        }
        return tokens;
    }

    public void deleteSubjectData(String subjectId) {
        subjectStore.remove(subjectId);
        subjectFilesMap.remove(subjectId);
    }
}
