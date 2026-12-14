package ai.studyagent.eval;

import ai.studyagent.config.EngineConfig;
import ai.studyagent.controller.StudyAgentFacade;
import ai.studyagent.domain.ChatResponse;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.io.Reader;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;
import org.json.JSONObject;

/** Persistent JSON-lines entry point used by the KUMA Java runner. */
public final class EvalMain {
    private EvalMain() {}

    public static void main(String[] args) {
        PrintStream jsonOut = System.out;
        System.setOut(new PrintStream(System.err, true, StandardCharsets.UTF_8));
        if (args.length != 1 || !"--eval-session".equals(args[0])) {
            System.err.println("Usage: java -jar my-agent.jar --eval-session");
            System.exit(2);
        }
        try {
            StudyAgentFacade facade = new StudyAgentFacade();
            EngineConfig config = new EngineConfig();
            boolean openAiCompatible = "openai".equalsIgnoreCase(config.getLlmProvider())
                    || "openai-compatible".equalsIgnoreCase(config.getLlmProvider())
                    || "lmstudio".equalsIgnoreCase(config.getLlmProvider());
            if (!facade.setEngineMode(!openAiCompatible, config))
                throw new IllegalStateException("Unable to configure requested LLM provider");
            facade.setWebSearchPermitted(false);
            String notesPath = resolveNotesDirectory();
            if (facade.ingestFolder("EECS3311", notesPath).getTotalChunksCreated() == 0)
                throw new IllegalStateException("No sample course notes could be loaded from " + notesPath);

            runJsonLines(new InputStreamReader(System.in, StandardCharsets.UTF_8), jsonOut,
                    facade, EvalTrace::fromSettings);
        } catch (Exception error) {
            System.err.println("Evaluation failed: " + error.getMessage());
            System.exit(1);
        }
    }

    static void runJsonLines(Reader reader, PrintStream output, StudyAgentFacade facade,
            EvalTraceFactory traceFactory) throws Exception {
        List<String> history = new ArrayList<>();
        BufferedReader input = reader instanceof BufferedReader buffered ? buffered : new BufferedReader(reader);
        String line;
        while ((line = input.readLine()) != null) {
            JsonObject request = JsonParser.parseString(line).getAsJsonObject();
            String id = request.get("id").getAsString();
            String question = request.get("input").getAsString();
            String answer;
            boolean exported = false;
            try (EvalTraceSession trace = traceFactory.create(new JSONObject(request.getAsJsonObject("otlp").toString()))) {
                EvalTelemetry.set(trace.telemetry());
                Span invocation = trace.telemetry().getTracer("ai.studyagent.eval")
                        .spanBuilder("invoke_agent studyagent").startSpan();
                try {
                    try (Scope ignored = invocation.makeCurrent()) {
                        ChatResponse response = facade.askQuestionForEvaluation("EECS3311", question, List.copyOf(history));
                        answer = response.getAnswerText();
                        invocation.setAttribute("gen_ai.operation.name", "invoke_agent");
                        invocation.setAttribute("gen_ai.output", answer);
                        invocation.setStatus(StatusCode.OK);
                    }
                } catch (Exception agentError) {
                    invocation.setStatus(StatusCode.ERROR);
                    throw agentError;
                } finally {
                    invocation.end();
                    EvalTelemetry.clear();
                }
                try {
                    trace.requireDelivered();
                    exported = true;
                } catch (RuntimeException exportError) {
                    System.err.println("Trace export incomplete; returning the actual answer: " + exportError.getMessage());
                }
            }
            history.add("User: " + question);
            history.add("Assistant: " + answer);
            JsonObject responseLine = new JsonObject();
            responseLine.addProperty("id", id);
            responseLine.addProperty("output", answer);
            responseLine.addProperty("telemetry_export_ok", exported);
            output.println(responseLine);
            output.flush();
            if (output.checkError()) throw new IllegalStateException("Response pipe closed");
        }
    }

    private static String resolveNotesDirectory() throws Exception {
        Path local = Path.of("sample-course-notes");
        if (Files.isDirectory(local)) return local.toString();
        return resolveBundledNotesDirectory();
    }

    static String resolveBundledNotesDirectory() throws Exception {
        Path extracted = Files.createTempDirectory("studyagent-eval-notes-");
        try (var stream = EvalMain.class.getResourceAsStream("/eval-data/EECS3311_Notes.txt")) {
            if (stream == null) throw new IllegalStateException("Bundled evaluation notes are missing");
            Files.copy(stream, extracted.resolve("EECS3311_Notes.txt"));
        }
        return extracted.toString();
    }
}
