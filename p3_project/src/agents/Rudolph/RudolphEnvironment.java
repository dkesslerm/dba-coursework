package agents.Rudolph;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import common.DBAClient;
import java.io.FileInputStream;
import java.util.Properties;

public class RudolphEnvironment {
    /*
        Rudolph's view of the rescue run: he joins the run created by Santa,
        activates and confirms the objectives, and reads the active objective.
    */

    private static final String ROLE = "RUDOLPH";

    // Link to DBA Lab
    private final DBAClient client;
    private final long challengeId;
    private String agentTypeId;
    private String runId;

    // Result of the last action
    private String lastActionStatus = "-";
    private String lastStatus = "-";
    private String lastReason = "-";

    // Loads the secrets and creates the client
    public RudolphEnvironment() throws Exception {
        Properties secrets = new Properties();
        try (FileInputStream in = new FileInputStream(".env")) {
            secrets.load(in);
        }
        client = new DBAClient(secrets.getProperty("DBA_LAB_URL"),
                               secrets.getProperty("DBA_TOKEN"));
        challengeId = Long.parseLong(secrets.getProperty("DBA_CHALLENGE_ID").trim());
    }

    // Joins the run created by Santa (Rudolph never creates or closes it)
    public void join(String runId) throws Exception {
        this.runId = runId;
        agentTypeId = client.findAgentTypeId(challengeId, ROLE);
        System.out.println("Rudolph joined run " + runId);
    }

    // Actuator: activates the first destination
    public boolean first() throws Exception {
        JsonObject request = new JsonObject();
        request.addProperty("kind", "FIRST");
        act(request);
        return lastActionStatus.equals("APPLIED") && lastStatus.equals("ACTIVE");
    }

    // Actuator: confirms the pickup of a reindeer and activates the next destination
    public boolean confirm(int objectiveId) throws Exception {
        JsonObject request = new JsonObject();
        request.addProperty("kind", "CONFIRM");
        request.addProperty("objectiveId", objectiveId);
        act(request);
        return lastActionStatus.equals("APPLIED") && lastStatus.equals("ACTIVE");
    }

    // Sensor: reads the active objective
    public Objective readObjective() throws Exception {
        JsonObject value = client.readSensor(runId, agentTypeId, "grid.rescue.objective");
        String kind = value.get("kind").getAsString();
        if (kind.equals("NONE")) {
            return new Objective(kind, -1, -1, -1);
        }
        return new Objective(kind,
                value.get("id").getAsInt(),
                value.get("x").getAsInt(),
                value.get("y").getAsInt());
    }

    // Sends Rudolph's only action (next-objective) with its request, and keeps the result
    private void act(JsonObject request) throws Exception {
        JsonObject response = client.sendAction(runId, agentTypeId, "grid.rescue.next-objective", request);
        lastActionStatus = response.get("actionStatus").getAsString();

        JsonObject control = response.getAsJsonObject("control");
        lastStatus = control.get("runStatus").getAsString();
        JsonElement reason = control.get("reasonCode");
        lastReason = (reason == null || reason.isJsonNull()) ? "-" : reason.getAsString();

        System.out.println("Rudolph next-objective " + request + " -> " + lastActionStatus
                + " | " + lastStatus + " (" + lastReason + ")");
    }

    public String getLastReason() {
        return lastReason;
    }
}