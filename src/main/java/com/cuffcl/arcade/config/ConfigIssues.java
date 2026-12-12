package com.cuffcl.arcade.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Collects human readable configuration problems instead of failing on the first one. */
public final class ConfigIssues {

    public enum Severity { WARNING, ERROR }

    public record Issue(Severity severity, String file, String path, String message) {
        @Override
        public String toString() {
            return "[" + severity + "] " + file + (path.isEmpty() ? "" : " @ " + path) + ": " + message;
        }
    }

    private final List<Issue> issues = new ArrayList<>();

    public void warn(String file, String path, String message) {
        issues.add(new Issue(Severity.WARNING, file, path, message));
    }

    public void error(String file, String path, String message) {
        issues.add(new Issue(Severity.ERROR, file, path, message));
    }

    public List<Issue> all() {
        return Collections.unmodifiableList(issues);
    }

    public boolean isEmpty() {
        return issues.isEmpty();
    }

    public void addAll(ConfigIssues other) {
        issues.addAll(other.issues);
    }
}
