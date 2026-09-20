package com.desktopdoctor.repair;

public record RepairResult(boolean success, String message) {

    public static RepairResult ok(String message) {
        return new RepairResult(true, message);
    }

    public static RepairResult failed(String message) {
        return new RepairResult(false, message);
    }
}
