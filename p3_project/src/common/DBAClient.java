package common;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class DBAClient {
    /*
        Talks to DBA Lab through its API. Shared by Santa, Rudolph and the search agent:
        each one uses the same run, but with its own agentTypeId.
        Each environment has its own client, so one client = one participant.
    */

    private final HttpClient http;
    private final String api;
    private final String token;

    // Id of this participant's last action whose result we know (-1: none yet)
    private long lastActionId = -1;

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

    // Reads one sensor and returns its value.
    // A read changes nothing, so if the connection drops we can simply read again once
    public JsonObject readSensor(String runId, String agentTypeId, String sensorId) throws Exception {
        String path = "/runs/" + runId + "/agents/" + agentTypeId + "/perceptions/" + sensorId;
        String json;
        try {
            json = post(path, null);
        } catch (IOException e) {
            System.out.println("Lost answer for " + sensorId + ", reading again");
            json = post(path, null);
        }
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
        String path = "/runs/" + runId + "/agents/" + agentTypeId + "/actions";
        JsonObject result;
        try {
            result = parse(post(path, body.toString()));
        } catch (Exception e) {
            // Lost answer (dropped connection or 503 RESULT_UNCONFIRMED): the action may or may not
            // have been recorded, so it must never be sent again blindly
            if (!(e instanceof IOException) && !String.valueOf(e.getMessage()).startsWith("HTTP error 503")) {
                throw e;
            }
            System.out.println("Lost answer for " + actionCode + ", checking with DBA Lab");
            result = recover(path, body.toString());
        }
        lastActionId = result.get("actionId").getAsLong();
        // Each environment reads and logs the result itself
        return result;
    }

    // Finds the result of an action whose answer was lost, with GET /actions/last.
    // We only have one action at a time, so a record newer than lastActionId is the lost one.
    // If there is none, the action was not recorded and sending it is safe
    private JsonObject recover(String path, String body) throws Exception {
        for (int attempt = 0; attempt < 10; attempt++) {
            Thread.sleep(1000);
            JsonObject last;
            try {
                last = parse(get(path + "/last"));
            } catch (IOException e) {
                continue;   // the connection dropped again: ask again
            } catch (Exception e) {
                if (!String.valueOf(e.getMessage()).startsWith("HTTP error 404")) {
                    throw e;
                }
                last = null;   // 404: this participant has no action recorded at all
            }
            if (last == null || last.get("actionId").getAsLong() <= lastActionId) {
                System.out.println("The action was not recorded, sending it again");
                return parse(post(path, body));
            }
            if (!last.get("actionStatus").getAsString().equals("STARTED")) {
                System.out.println("Recovered the result: " + last.get("actionStatus").getAsString());
                return last;
            }
            // STARTED: DBA Lab is still processing it, ask again
        }
        throw new Exception("Could not get the result of the lost action");
    }
}
