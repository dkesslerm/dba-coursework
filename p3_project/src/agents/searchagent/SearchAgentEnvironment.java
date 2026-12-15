package agents.searchagent;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import common.DBAClient;
import java.io.FileInputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import policy.GridPolicy;
import policy.Position;

public class SearchAgentEnvironment {
    /*
        The search agent's view of the rescue run (adapted from GridEnvironment in P2).
        It joins the run created by Santa, reads the sensors, keeps the known map
        and moves. The map is kept for the whole run, from one reindeer to the next.

        To save requests, the position and the energy are read once, then tracked locally:
        an APPLIED move changes the position by one cell and costs 1 unit of energy.
        If a move is REJECTED or its answer is lost, they must be read again (see isSynced()).
    */

    private static final String ROLE = "PRINCIPAL";

    // Link to DBA Lab
    private final DBAClient client;
    private final long challengeId;
    private String agentTypeId;
    private String runId;

    // State
    private Position currentPosition;
    // Known map: every cell the bumpers have reported. True is blocked, False is free
    private final Map<Position, Boolean> grid = new HashMap<>();
    private double remainingEnergy;
    // True while the local position and energy are known to match DBA Lab
    private boolean synced = false;

    // Result of the last move
    private String lastStatus = "-";
    private String lastReason = "-";

    // Loads the secrets and creates the client
    public SearchAgentEnvironment() throws Exception {
        Properties secrets = new Properties();
        try (FileInputStream in = new FileInputStream(".env")) {
            secrets.load(in);
        }
        client = new DBAClient(secrets.getProperty("DBA_LAB_URL"),
                               secrets.getProperty("DBA_TOKEN"));
        challengeId = Long.parseLong(secrets.getProperty("DBA_CHALLENGE_ID").trim());
    }

    // Joins the run created by Santa. Only called after the validation:
    // reading a sensor before it makes the run fail
    public void join(String runId) throws Exception {
        this.runId = runId;
        agentTypeId = client.findAgentTypeId(challengeId, ROLE);
        System.out.println("Searcher joined run " + runId);
    }

    // Sensor: reads the current position (through sync(), which keeps track of it)
    private void readPosition() throws Exception {
        JsonObject position = client.readSensor(runId, agentTypeId, "grid.position");
        currentPosition = new Position(position.get("x").getAsInt(), position.get("y").getAsInt());
    }

    // Sensor: writes the 4 neighbours into the known map (the position must be known: sync() first).
    // y counts from the top, so north is y - 1
    public void readBumpers() throws Exception {
        JsonObject bumper = client.readSensor(runId, agentTypeId, "grid.bumpers");
        grid.put(currentPosition.move(0, -1), bumper.get("north").getAsBoolean());
        grid.put(currentPosition.move(1, 0), bumper.get("east").getAsBoolean());
        grid.put(currentPosition.move(0, 1), bumper.get("south").getAsBoolean());
        grid.put(currentPosition.move(-1, 0), bumper.get("west").getAsBoolean());
    }

    // Sensor: reads the remaining energy, -1 if the energy is unlimited (through sync())
    private void readEnergy() throws Exception {
        JsonObject energy = client.readSensor(runId, agentTypeId, "grid.energy");
        remainingEnergy = energy.has("remaining") ? energy.get("remaining").getAsDouble() : -1;
    }

    // Reads the position and the energy from DBA Lab, after which the local tracking can go on
    public void sync() throws Exception {
        readPosition();
        readEnergy();
        synced = true;
    }

    // Moves one cell, returns true if the run is still active.
    // An APPLIED move can still end the run (e.g. no energy left), so we check runStatus
    public boolean move(String action) throws Exception {
        // Until the answer is read, we do not know if the move happened (lost answer -> exception)
        synced = false;
        JsonObject response = client.sendAction(runId, agentTypeId, action, null);
        if (response.get("actionStatus").getAsString().equals("APPLIED")) {
            // The move happened: update the position and the energy locally
            currentPosition = switch (action) {
                case GridPolicy.ACTION_NORTH -> currentPosition.move(0, -1);
                case GridPolicy.ACTION_EAST -> currentPosition.move(1, 0);
                case GridPolicy.ACTION_SOUTH -> currentPosition.move(0, 1);
                default -> currentPosition.move(-1, 0);
            };
            if (remainingEnergy >= 0) {
                remainingEnergy--;   // stays at -1 if the energy is unlimited
            }
            synced = true;
        } else {
            System.out.println("Move rejected : " + response.get("reasonCode"));
        }
        JsonObject control = response.getAsJsonObject("control");
        lastStatus = control.get("runStatus").getAsString();
        JsonElement reason = control.get("reasonCode");
        // reasonCode is null while nothing special happens
        lastReason = (reason == null || reason.isJsonNull()) ? "-" : reason.getAsString();
        return lastStatus.equals("ACTIVE");
    }

    public boolean isSynced() {
        return synced;
    }

    public Position getCurrentPosition() {
        return currentPosition;
    }

    public Map<Position, Boolean> getGrid() {
        return grid;
    }

    public double getRemainingEnergy() {
        return remainingEnergy;
    }

    public String getLastStatus() {
        return lastStatus;
    }

    public String getLastReason() {
        return lastReason;
    }
}
