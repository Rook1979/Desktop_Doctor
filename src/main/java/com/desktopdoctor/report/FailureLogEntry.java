package com.desktopdoctor.report;

public record FailureLogEntry(String timeCreated, String source, String eventId, String level, String message) {
}
