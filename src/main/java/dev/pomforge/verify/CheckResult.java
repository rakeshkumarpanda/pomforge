package dev.pomforge.verify;

import java.util.ArrayList;
import java.util.List;

/** Outcome of one quality gate. */
public class CheckResult {
    public enum Status { PASSED, FAILED, SKIPPED }

    public final String gate;
    public Status status;
    public List<String> messages = new ArrayList<>();

    public CheckResult(String gate, Status status) {
        this.gate = gate;
        this.status = status;
    }

    public static CheckResult passed(String gate, String msg) {
        CheckResult r = new CheckResult(gate, Status.PASSED);
        if (msg != null) r.messages.add(msg);
        return r;
    }

    public static CheckResult failed(String gate, String msg) {
        CheckResult r = new CheckResult(gate, Status.FAILED);
        if (msg != null) r.messages.add(msg);
        return r;
    }

    public static CheckResult skipped(String gate, String msg) {
        CheckResult r = new CheckResult(gate, Status.SKIPPED);
        if (msg != null) r.messages.add(msg);
        return r;
    }

    @Override
    public String toString() {
        return gate + ": " + status + (messages.isEmpty() ? "" : " (" + String.join("; ", messages) + ")");
    }
}
