package ai.studyagent.eval;

import org.json.JSONObject;

@FunctionalInterface
interface EvalTraceFactory {
    EvalTraceSession create(JSONObject settings);
}
