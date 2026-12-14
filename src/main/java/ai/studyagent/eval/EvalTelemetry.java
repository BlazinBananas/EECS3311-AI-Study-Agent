package ai.studyagent.eval;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import java.util.List;

/** Per-input telemetry context used by evaluation-only model and retrieval spans. */
public final class EvalTelemetry {
    private static final ThreadLocal<Tracer> CURRENT = new ThreadLocal<>();
    private EvalTelemetry() {}

    static void set(OpenTelemetry telemetry) { CURRENT.set(telemetry.getTracer("ai.studyagent.eval")); }
    static void clear() { CURRENT.remove(); }

    public static Span startToolSpan(String operation, String toolName) {
        Tracer tracer = CURRENT.get();
        if (tracer == null) return Span.getInvalid();
        Span span = tracer.spanBuilder("execute_tool " + toolName).setSpanKind(SpanKind.INTERNAL).startSpan();
        span.setAttribute("gen_ai.operation.name", "execute_tool");
        span.setAttribute("gen_ai.tool.name", toolName);
        span.setAttribute("gen_ai.tool.call.arguments", operation);
        return span;
    }

    public static Span startModelSpan(String prompt, List<String> context) {
        Tracer tracer = CURRENT.get();
        if (tracer == null) return Span.getInvalid();
        Span span = tracer.spanBuilder("chat " + System.getenv().getOrDefault("OPENAI_MODEL", "study-agent-model"))
                .setSpanKind(SpanKind.CLIENT).startSpan();
        span.setAttribute("gen_ai.operation.name", "chat");
        span.setAttribute("gen_ai.system", System.getenv().getOrDefault("LLM_PROVIDER", "ollama"));
        span.setAttribute("gen_ai.request.model", System.getenv().getOrDefault("OPENAI_MODEL", "study-agent-model"));
        span.setAttribute("gen_ai.input.messages", "[{\"role\":\"system\",\"content\":" + new com.google.gson.Gson().toJson(String.join("\n---\n", context)) + "},{\"role\":\"user\",\"content\":" + new com.google.gson.Gson().toJson(prompt) + "}]");
        return span;
    }
}
