package agents.santa;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import common.DBAClient;
import gui.MissionView;
import java.io.FileInputStream;
import java.util.Properties;

public class SantaEnvironment {
    /*
        Santa's view of the rescue run: it creates the run, and exposes
        the two mission actions (validate and deliver) without any decision logic.
    */

    private static final String ROLE = "SANTA";

    // Link to DBA Lab
    private final DBAClient client;
    private final long challengeId;
    private String agentTypeId;
    private String runId;
    private boolean runActive = false;

    // Result of the last action
    private String lastActionStatus = "-";
    private String lastStatus = "-";
    private String lastReason = "-";

    // Loads the secrets and creates the client, no run is started yet
    public SantaEnvironment() throws Exception {
        Properties secrets = new Properties();
        try (FileInputStream in = new FileInputStream(".env")) {
            secrets.load(in);
        }
        client = new DBAClient(secrets.getProperty("DBA_LAB_URL"),
                               secrets.getProperty("DBA_TOKEN"));
        challengeId = Long.parseLong(secrets.getProperty("DBA_CHALLENGE_ID").trim());
    }

    // Creates the run (only Santa does it). This registers the three participants
    public void start() throws Exception {
        agentTypeId = client.findAgentTypeId(challengeId, ROLE);
        MissionView.action("santa", "POST /runs challenge " + challengeId);
        runId = client.startRun(challengeId);
        MissionView.answer("santa", "runId=" + runId);
        runActive = true;
        System.out.println("Santa started run " + runId + " on challenge " + challengeId);
    }

    // Asks DBA Lab whether the candidate is accepted (random draw)
    public boolean validate() throws Exception {
        act("grid.rescue.validate");
        return lastActionStatus.equals("APPLIED") && lastStatus.equals("ACTIVE");
    }

    // Asks DBA Lab to check that all the reindeer are at the cabin
    public boolean deliver() throws Exception {
        act("grid.rescue.deliver");
        return lastStatus.equals("SUCCEEDED") && lastReason.equals("RESCUE_DELIVERED");
    }

    // Sends one of Santa's actions and keeps its result
    private void act(String actionCode) throws Exception {
        MissionView.action("santa", actionCode);
        JsonObject response = client.sendAction(runId, agentTypeId, actionCode, null);
        lastActionStatus = response.get("actionStatus").getAsString();

        JsonObject control = response.getAsJsonObject("control");
        lastStatus = control.get("runStatus").getAsString();
        JsonElement reason = control.get("reasonCode");
        // reasonCode is null while nothing special happens
        lastReason = (reason == null || reason.isJsonNull()) ? "-" : reason.getAsString();
        runActive = lastStatus.equals("ACTIVE");
        MissionView.answer("santa", lastActionStatus + " | " + lastStatus + " (" + lastReason + ")");

        System.out.println("Santa " + actionCode + " -> " + lastActionStatus
                + " | " + lastStatus + " (" + lastReason + ")");
    }

    public String getRunId() {
        return runId;
    }

    public String getLastReason() {
        return lastReason;
    }

    // Closes the run if it is still active (e.g. after an error)
    public void close() throws Exception {
        if (runActive) {
            MissionView.action("santa", "close run " + runId);
            client.closeRun(runId);
            runActive = false;
            System.out.println("Run " + runId + " closed");
        }
    }
}
