package server.monitor.model;

import java.time.Duration;

public record Privilege(String type, Long durationSeconds) {
    public Duration duration() { return durationSeconds == null ? null : Duration.ofSeconds(durationSeconds); }
}
