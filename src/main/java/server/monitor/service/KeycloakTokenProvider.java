package server.monitor.service;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import server.monitor.logging.Logger;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;

public class KeycloakTokenProvider {
    private final HttpClient http = HttpClient.newHttpClient();
    private final String tokenUrl, clientId, clientSecret;
    private String token;
    private Instant expiresAt = Instant.EPOCH;
    private CompletableFuture<String> tokenRequest;
    private Logger logger;
    public KeycloakTokenProvider(String realmUrl, String clientId, String clientSecret, Logger logger) {
        this.tokenUrl = realmUrl + "/protocol/openid-connect/token";
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.logger = logger;
    }

    public synchronized CompletableFuture<String> getToken() {
        if (token != null && Instant.now().isBefore(expiresAt.minusSeconds(30))){
            return CompletableFuture.completedFuture(token);
        }
        if (tokenRequest != null && !tokenRequest.isDone()) return tokenRequest;

        tokenRequest = http.sendAsync(
                        HttpRequest.newBuilder(URI.create(tokenUrl))
                                .timeout(Duration.ofSeconds(10))
                                .header("Content-Type", "application/x-www-form-urlencoded")
                                .POST(HttpRequest.BodyPublishers.ofString( "grant_type=client_credentials"
                                        + "&client_id=" + URLEncoder.encode(clientId, StandardCharsets.UTF_8)
                                        + "&client_secret=" + URLEncoder.encode(clientSecret, StandardCharsets.UTF_8)))
                                .build(),
                        HttpResponse.BodyHandlers.ofString())
                .thenApply(res -> {
                    if (res.statusCode() != 200)
                        logger.log("ERROR", tokenUrl, "Keycloak responded with status: " + res.statusCode());
                    JsonObject j = JsonParser.parseString(res.body()).getAsJsonObject();
                    synchronized (this) {
                        token = j.get("access_token").getAsString();
                        expiresAt = Instant.now().plusSeconds(j.get("expires_in").getAsLong());
                        return token;
                    }
                });
        return tokenRequest;
    }
}
