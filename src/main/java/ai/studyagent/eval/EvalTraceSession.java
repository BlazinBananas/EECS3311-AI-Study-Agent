package ai.studyagent.eval;

import io.opentelemetry.api.OpenTelemetry;

interface EvalTraceSession extends AutoCloseable {
    OpenTelemetry telemetry();
    void requireDelivered();
    @Override void close();
}
