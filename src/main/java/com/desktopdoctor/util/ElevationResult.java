package com.desktopdoctor.util;

public record ElevationResult(boolean success, String message) {

    public static ElevationResult ok() {
        return new ElevationResult(true, null);
    }

    public static ElevationResult failed(String message) {
        return new ElevationResult(false, message);
    }
}
