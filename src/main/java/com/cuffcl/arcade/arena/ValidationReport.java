package com.cuffcl.arcade.arena;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Checklist style result of validating an arena. */
public final class ValidationReport {

    public enum Status { OK, WARNING, FAILED }

    public record Check(Status status, String label, String detail) { }

    private final String arenaId;
    private final List<Check> checks = new ArrayList<>();

    public ValidationReport(String arenaId) {
        this.arenaId = arenaId;
    }

    public ValidationReport ok(String label) {
        checks.add(new Check(Status.OK, label, ""));
        return this;
    }

    public ValidationReport warn(String label, String detail) {
        checks.add(new Check(Status.WARNING, label, detail));
        return this;
    }

    public ValidationReport fail(String label, String detail) {
        checks.add(new Check(Status.FAILED, label, detail));
        return this;
    }

    public ValidationReport check(boolean condition, String label, String failureDetail) {
        return condition ? ok(label) : fail(label, failureDetail);
    }

    public String arenaId() {
        return arenaId;
    }

    public List<Check> checks() {
        return Collections.unmodifiableList(checks);
    }

    public boolean isValid() {
        return checks.stream().noneMatch(c -> c.status() == Status.FAILED);
    }

    public List<Check> failures() {
        return checks.stream().filter(c -> c.status() == Status.FAILED).toList();
    }

    public List<Check> warnings() {
        return checks.stream().filter(c -> c.status() == Status.WARNING).toList();
    }
}
