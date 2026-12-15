package agents.rudolph;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import common.DBAClient;
import gui.MissionView;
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

    // Activates the first destination
    public boolean first() throws Exception {
        JsonObject request = new JsonObject();
        request.addProperty("kind", "FIRST");
        act(request);
        return lastActionStatus.equals("APPLIED") && lastStatus.equals("ACTIVE");
    }

    // Confirms the pickup of a reindeer and activates the next destination
    public boolean confirm(int objectiveId) throws Exception {
        JsonObject request = new JsonObject();
        request.addProperty("kind", "CONFIRM");
        request.addProperty("objectiveId", objectiveId);
        act(request);
        return lastActionStatus.equals("APPLIED") && lastStatus.equals("ACTIVE");
    }

    // Sensor: reads the active objective (always after FIRST, so never NONE)
    public Objective readObjective() throws Exception {
        MissionView.sensor("rudolph", "grid.rescue.objective");
        JsonObject value = client.readSensor(runId, agentTypeId, "grid.rescue.objective");
        Objective objective = new Objective(value.get("kind").getAsString(),
                value.get("id").getAsInt(),
                value.get("x").getAsInt(),
                value.get("y").getAsInt());
        MissionView.answer("rudolph", objective.toMessage());
        return objective;
    }

    // Sends Rudolph's only action (next-objective) with its request, and keeps the result
    private void act(JsonObject request) throws Exception {
        MissionView.action("rudolph", "next-objective " + request);
        JsonObject response = client.sendAction(runId, agentTypeId, "grid.rescue.next-objective", request);
        lastActionStatus = response.get("actionStatus").getAsString();

        JsonObject control = response.getAsJsonObject("control");
        lastStatus = control.get("runStatus").getAsString();
        JsonElement reason = control.get("reasonCode");
        // reasonCode is null while nothing special happens
        lastReason = (reason == null || reason.isJsonNull()) ? "-" : reason.getAsString();

        MissionView.answer("rudolph", lastActionStatus + " | " + lastStatus + " (" + lastReason + ")");
        System.out.println("Rudolph next-objective " + request + " -> " + lastActionStatus
                + " | " + lastStatus + " (" + lastReason + ")");
    }

    public String getLastReason() {
        return lastReason;
    }
}