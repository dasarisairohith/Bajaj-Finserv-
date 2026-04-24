import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Main {
    private static final String BASE_URL = "https://devapigw.vidalhealthtpa.com/srm-quiz-task";
    private static final String DEFAULT_REG_NO = "RA2311003011219";
    private static final Gson GSON = new Gson();

    public static void main(String[] args) {
        String regNo = DEFAULT_REG_NO;
        boolean noSubmit = false;

        for (String arg : args) {
            if ("--no-submit".equals(arg)) {
                noSubmit = true;
            } else if (arg.startsWith("--reg-no=")) {
                regNo = arg.substring("--reg-no=".length());
            }
        }

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(30))
                .build();

        try {
            List<Event> allEvents = pollMessages(client, regNo, 10, 5000, 3);
            List<LeaderboardRow> leaderboard = dedupeAndAggregate(allEvents);
            int totalScore = leaderboard.stream().mapToInt(row -> row.totalScore).sum();

            System.out.println("\nFinal Leaderboard:");
            for (LeaderboardRow row : leaderboard) {
                System.out.println("- " + row.participant + ": " + row.totalScore);
            }
            System.out.println("Combined total score: " + totalScore);

            if (noSubmit) {
                System.out.println("\nSkipping submit (--no-submit enabled).");
                return;
            }

            SubmitRequest submitRequest = new SubmitRequest(regNo, leaderboard);
            SubmitResponse submitResponse = postJson(
                    client,
                    BASE_URL + "/quiz/submit",
                    submitRequest,
                    SubmitResponse.class
            );

            System.out.println("\nSubmit response:");
            System.out.println("isCorrect: " + submitResponse.isCorrect);
            System.out.println("isIdempotent: " + submitResponse.isIdempotent);
            System.out.println("submittedTotal: " + submitResponse.submittedTotal);
            System.out.println("expectedTotal: " + submitResponse.expectedTotal);
            System.out.println("message: " + submitResponse.message);
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    private static List<Event> pollMessages(HttpClient client, String regNo, int polls, long delayMs, int retryCount)
            throws Exception {
        List<Event> allEvents = new ArrayList<>();

        for (int poll = 0; poll < polls; poll++) {
            String query = "regNo=" + URLEncoder.encode(regNo, StandardCharsets.UTF_8)
                    + "&poll=" + poll;
            String url = BASE_URL + "/quiz/messages?" + query;

            System.out.println("Polling " + poll + "/9...");
            MessageResponse response = null;

            for (int attempt = 1; attempt <= retryCount; attempt++) {
                try {
                    response = getJson(client, url, MessageResponse.class);
                    break;
                } catch (RuntimeException ex) {
                    if (attempt == retryCount) {
                        throw ex;
                    }
                    System.out.println("Poll " + poll + " failed. Retrying (" + attempt + "/" + retryCount + ")...");
                    Thread.sleep(2000);
                }
            }

            List<Event> events = response != null && response.events != null
                    ? response.events
                    : List.of();
            allEvents.addAll(events);
            System.out.println("Received " + events.size() + " events (running total: " + allEvents.size() + ")");

            if (poll < polls - 1) {
                Thread.sleep(delayMs);
            }
        }

        return allEvents;
    }

    private static List<LeaderboardRow> dedupeAndAggregate(List<Event> events) {
        Set<String> seen = new HashSet<>();
        Map<String, Integer> scores = new LinkedHashMap<>();

        for (Event event : events) {
            String key = event.roundId + "|" + event.participant;
            if (seen.contains(key)) {
                continue;
            }
            seen.add(key);
            scores.put(event.participant, scores.getOrDefault(event.participant, 0) + event.score);
        }

        List<LeaderboardRow> leaderboard = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : scores.entrySet()) {
            leaderboard.add(new LeaderboardRow(entry.getKey(), entry.getValue()));
        }
        leaderboard.sort(
                Comparator.comparingInt((LeaderboardRow row) -> row.totalScore).reversed()
                        .thenComparing(row -> row.participant)
        );
        return leaderboard;
    }

    private static <T> T getJson(HttpClient client, String url, Class<T> responseType)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new RuntimeException("HTTP " + response.statusCode() + " from " + url);
        }
        return GSON.fromJson(response.body(), responseType);
    }

    private static <T> T postJson(HttpClient client, String url, Object payload, Class<T> responseType)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload)))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new RuntimeException("HTTP " + response.statusCode() + " from " + url);
        }
        return GSON.fromJson(response.body(), responseType);
    }

    static class MessageResponse {
        String regNo;
        String setId;
        int pollIndex;
        List<Event> events;
    }

    static class Event {
        String roundId;
        String participant;
        int score;
    }

    static class LeaderboardRow {
        String participant;
        int totalScore;

        LeaderboardRow(String participant, int totalScore) {
            this.participant = participant;
            this.totalScore = totalScore;
        }
    }

    static class SubmitRequest {
        String regNo;
        List<LeaderboardRow> leaderboard;

        SubmitRequest(String regNo, List<LeaderboardRow> leaderboard) {
            this.regNo = regNo;
            this.leaderboard = leaderboard;
        }
    }

    static class SubmitResponse {
        boolean isCorrect;
        boolean isIdempotent;
        int submittedTotal;
        int expectedTotal;
        String message;

        @SerializedName("isCorrect")
        public void setIsCorrect(boolean isCorrect) {
            this.isCorrect = isCorrect;
        }

        @SerializedName("isIdempotent")
        public void setIsIdempotent(boolean isIdempotent) {
            this.isIdempotent = isIdempotent;
        }
    }
}
