package ai.studyagent;

import ai.studyagent.eval.EvalMain;
import ai.studyagent.ui.CLI;
import ai.studyagent.ui.MainGUI;

/** Keeps the packaged JAR's GUI default while exposing explicit CLI and evaluation modes. */
public final class AppLauncher {
    private AppLauncher() {}

    public static void main(String[] args) {
        if (args.length == 1 && "--eval-session".equals(args[0])) {
            EvalMain.main(args);
        } else if (args.length == 1 && "--cli".equals(args[0])) {
            CLI.main(new String[0]);
        } else if (args.length == 0) {
            MainGUI.main(args);
        } else {
            System.err.println("Usage: java -jar study-agent-1.0.0.jar [--eval-session|--cli]");
            System.exit(2);
        }
    }
}
