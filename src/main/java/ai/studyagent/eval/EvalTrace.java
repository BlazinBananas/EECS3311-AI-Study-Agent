package ai.studyagent.eval;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.exporter.otlp.http.trace.OtlpHttpSpanExporter;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import java.time.Duration;
import java.util.Collection;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/** Creates, flushes, and verifies one OTLP trace export for one KUMA input. */
final class EvalTrace implements EvalTraceSession {
    private final CheckedExporter exporter;
    private final SdkTracerProvider provider;
    private final OpenTelemetry telemetry;

    private EvalTrace(CheckedExporter exporter) {
        this.exporter = exporter;
        provider = SdkTracerProvider.builder().addSpanProcessor(SimpleSpanProcessor.create(exporter)).build();
        telemetry = OpenTelemetrySdk.builder().setTracerProvider(provider).build();
    }

    static EvalTrace fromSettings(JSONObject settings) {
        String endpoint = settings.getString("OTEL_EXPORTER_OTLP_TRACES_ENDPOINT");
        String protocol = settings.getString("OTEL_EXPORTER_OTLP_TRACES_PROTOCOL");
        String headers = settings.getString("OTEL_EXPORTER_OTLP_TRACES_HEADERS");
        if (!protocol.equals("http/protobuf") || !headers.startsWith("Authorization=Bearer "))
            throw new IllegalStateException("Unexpected OTLP settings from the course runner");
        SpanExporter delegate = OtlpHttpSpanExporter.builder().setEndpoint(endpoint)
                .addHeader("Authorization", headers.substring("Authorization=".length()))
                .setTimeout(Duration.ofSeconds(3)).build();
        return new EvalTrace(new CheckedExporter(delegate));
    }

    Tracer tracer() { return provider.get("ai.studyagent.eval"); }
    @Override public OpenTelemetry telemetry() { return telemetry; }

    @Override public void requireDelivered() {
        boolean flushed = provider.forceFlush().join(4, TimeUnit.SECONDS).isSuccess();
        boolean delivered = !exporter.results.isEmpty()
                && CompletableResultCode.ofAll(exporter.results).join(4, TimeUnit.SECONDS).isSuccess();
        if (!flushed || !delivered) throw new IllegalStateException("OTLP trace export failed");
    }

    @Override public void close() { provider.close(); }

    private static final class CheckedExporter implements SpanExporter {
        private final SpanExporter delegate;
        private final Collection<CompletableResultCode> results = new ConcurrentLinkedQueue<>();
        CheckedExporter(SpanExporter delegate) { this.delegate = delegate; }
        @Override public CompletableResultCode export(Collection<SpanData> spans) {
            CompletableResultCode result = delegate.export(spans); results.add(result); return result;
        }
        @Override public CompletableResultCode flush() { return delegate.flush(); }
        @Override public CompletableResultCode shutdown() { return delegate.shutdown(); }
    }
}
