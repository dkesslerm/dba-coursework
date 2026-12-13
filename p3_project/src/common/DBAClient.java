package common;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class DBAClient {
    /*
        Talks to DBA Lab through its API. Shared by Santa, Rudolph and the search agent:
        each one uses the same run, but with its own agentTypeId.
    */

    private final HttpClient http;
    private final String api;
    private final String token;

    public DBAClient(String baseUrl, String token) {
        this.http = HttpClient.newHttpClient();
        this.api = baseUrl + "/api/v1";
        this.token = token;
    }

    // ===== HTTP (same as P2) =====

    private String get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(api + path))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        return send(request);
    }

    // jsonBody is null when the request has no body (sensors, close)
    private String post(String path, String jsonBody) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(api + path))
                .header("Authorization", "Bearer " + token);
        if (jsonBody == null) {
            builder.POST(HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json")
                   .POST(HttpRequest.BodyPublishers.ofString(jsonBody));
        }
        return send(builder.build());
    }

    // Any status other than 2xx becomes an exception
    private String send(HttpRequest request) throws Exception {
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            throw new Exception("HTTP error " + status + " : " + response.body());
        }
        return response.body();
    }

    private JsonObject parse(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    // ===== Challenge and run =====

    // The agentTypeId of a role (SANTA, PRINCIPAL or RUDOLPH): it changes from one map to another
    public String findAgentTypeId(long challengeId, String roleCode) throws Exception {
        JsonObject root = parse(get("/challenges/" + challengeId));
        // The details may come directly or inside a "challenge" object
        JsonObject challenge = root.has("challenge") ? root.getAsJsonObject("challenge") : root;
        for (JsonElement element : challenge.getAsJsonArray("agents")) {
            JsonObject agent = element.getAsJsonObject();
            if (agent.get("roleCode").getAsString().equals(roleCode)) {
                return agent.get("agentTypeId").getAsString();
            }
        }
        throw new Exception("No role " + roleCode + " in challenge " + challengeId);
    }

    // Starts a run (only Santa does it) and returns its runId
    public String startRun(long challengeId) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("challengeId", challengeId);
        JsonObject root = parse(post("/runs", body.toString()));
        return root.getAsJsonObject("control").get("runId").getAsString();
    }

    // Abandons an active run
    public void closeRun(String runId) throws Exception {
        post("/runs/" + runId + "/close", null);
    }

    // ===== Operations of one participant: /runs/{runId}/agents/{agentTypeId}/... =====

    // Reads one sensor and returns its value
    public JsonObject readSensor(String runId, String agentTypeId, String sensorId) throws Exception {
        String json = post("/runs/" + runId + "/agents/" + agentTypeId + "/perceptions/" + sensorId, null);
        return parse(json).getAsJsonObject("value");
    }

    // Sends an action. request is null except for Rudolph (FIRST, CONFIRM).
    // Returns the whole response: actionId, actionStatus, reasonCode and control
    public JsonObject sendAction(String runId, String agentTypeId, String actionCode,
                                 JsonObject request) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("actionCode", actionCode);
        if (request != null) {
            body.add("request", request);
        }
        JsonObject root = parse(post("/runs/" + runId + "/agents/" + agentTypeId + "/actions", body.toString()));
        if (!root.get("actionStatus").getAsString().equals("APPLIED")) {
            System.out.println("Action rejected : " + root.get("reasonCode"));
        }
        return root;
    }
}
