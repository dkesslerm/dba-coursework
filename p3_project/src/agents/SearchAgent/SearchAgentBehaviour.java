package agents.SearchAgent;

import gui.GridView;
import gui.MissionView;
import jade.core.AID;
import jade.core.Agent;
import jade.core.behaviours.Behaviour;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;
import policy.GridPolicy;
import policy.Position;

public class SearchAgentBehaviour extends Behaviour {
    /*
        Step 0: volunteers to Santa through the elf, joins the run and gives the runId to Rudolph.
        Step 1: navigates to the current destination, one move per cycle (see -> decide -> act).
                On arrival: tells Rudolph (reindeer) and gets the next destination,
                or reports the delivery to Santa through the elf (cabin).
    */

    private final SearchAgentEnvironment env;
    private final GridPolicy policy;
    private final GridView view;
    private int step = 0;
    private boolean finished = false;

    // Last messages received, kept to answer in the same conversation
    private ACLMessage santaMessage;
    private ACLMessage rudolphMessage;
    private int translations = 0;

    // Current destination, given by Rudolph
    private String targetKind;
    private int targetId;
    private Position target;
    private int moves = 0;
    // Value of moves when the current destination was received
    private int movesAtStart = 0;

    // Network errors in a row during the navigation
    private int errors = 0;

    public SearchAgentBehaviour(Agent agent, SearchAgentEnvironment env, GridPolicy policy, GridView view) {
        super(agent);
        this.env = env;
        this.policy = policy;
        this.view = view;
    }

    @Override
    public void action() {
        try {
            switch (step) {
                case 0 -> startMission();
                case 1 -> navigate();
            }
            errors = 0;
        } catch (Exception e) {
            // While moving, a lost answer is not fatal: the next cycle reads the position again,
            // so we see if the last move was applied and never replay it blindly.
            // Wait a bit first: DBA Lab may still be busy with the last move (409 RUN_BUSY)
            if (step == 1 && errors < 3) {
                errors++;
                System.out.println("Searcher network error, trying again : " + e.getMessage());
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ignored) {
                }
                return;
            }
            System.out.println("Searcher error : " + e.getMessage());
            finish();
        }
    }

    // ===== Step 0: volunteer, then get the first destination =====

    private void startMission() throws Exception {
        // 1. Volunteer: translate, then propose to Santa
        String proposal = askElf("Bro I volunteer. En Plan");
        if (proposal == null) {
            finish();
            return;
        }
        // Agents are addressed by their local name, set in the jade.Boot command
        ACLMessage propose = new ACLMessage(ACLMessage.PROPOSE);
        propose.addReceiver(new AID("santa", AID.ISLOCALNAME));
        propose.setConversationId("rescue-mission");
        propose.setContent(proposal);
        MissionView.send(myAgent, propose);
        System.out.println("Searcher proposed: " + proposal);

        // 2. Santa's answer, translated before acting on it
        santaMessage = myAgent.blockingReceive(MessageTemplate.MatchConversationId("rescue-mission"));
        String answer = askElf(santaMessage.getContent());
        System.out.println("Santa says: " + answer);
        if (santaMessage.getPerformative() != ACLMessage.ACCEPT_PROPOSAL || answer == null) {
            System.out.println("Not accepted, end of the mission");
            finish();
            return;
        }
        // "Bro Accepted runId=4839. En Plan" -> "4839"
        String runId = answer.replaceAll(".*runId=(\\d+).*", "$1");

        // 3. Join the run (only now: reading a sensor before the validation makes the run fail)
        env.join(runId);

        // 4. Give the runId to Rudolph and get the first destination
        ACLMessage toRudolph = new ACLMessage(ACLMessage.REQUEST);
        toRudolph.addReceiver(new AID("rudolph", AID.ISLOCALNAME));
        toRudolph.setConversationId("reindeer");
        toRudolph.setContent("runId=" + runId);
        MissionView.send(myAgent, toRudolph);

        if (receiveDestination()) {
            step = 1;
        }
    }

    // ===== Step 1: one move towards the destination (see -> decide -> act) =====

    private void navigate() throws Exception {
        // See: the position and the energy are tracked locally. They are read from DBA Lab
        // at the start, after a rejected or lost move, and when we think we are on the target
        // (a wrong position when Rudolph confirms makes the run fail)
        if (!env.isSynced() || env.getCurrentPosition().equals(target)) {
            env.sync();
        }
        if (env.getCurrentPosition().equals(target)) {
            arrive();
            return;
        }
        env.readBumpers();

        // Decide: A* over the known map
        Position from = env.getCurrentPosition();
        String action = policy.decide(from, target, env.getGrid());

        // Act: one move, stop if the run is no longer active
        boolean active = env.move(action);
        moves++;

        // Show the move: console, grid and sequence diagram
        String destination = targetKind + " " + targetId + " " + target;
        String line = "Move " + moves + " | from " + from + " | " + action.replace("grid.move.", "")
                + " | energy " + env.getRemainingEnergy() + " | going to " + destination;
        System.out.println(line);
        view.update(from, target, env.getGrid(), policy.getLastPath(), line);
        MissionView.moving("searcher", "moving to " + destination + " | " + (moves - movesAtStart)
                + " moves | energy " + env.getRemainingEnergy());
        if (!active) {
            System.out.println("End of run : " + env.getLastStatus() + " (" + env.getLastReason() + ")");
            finish();
        }
    }

    // ===== Arrival =====

    private void arrive() throws Exception {
        System.out.println("Arrived at " + targetKind + " " + targetId + " " + target
                + " after " + moves + " moves, energy " + env.getRemainingEnergy());

        if (targetKind.equals("CABIN")) {
            reportDelivery();
            finish();
            return;
        }

        // A reindeer: Rudolph confirms the pickup and sends the next destination
        view.addReached(target);
        // Answer Rudolph's last message, to stay in the "reindeer" conversation
        ACLMessage arrived = rudolphMessage.createReply(ACLMessage.REQUEST);
        arrived.setContent("arrived id=" + targetId);
        MissionView.send(myAgent, arrived);
        if (!receiveDestination()) {
            finish();
        }
    }

    // Waits for Rudolph's answer and reads the new destination. Returns false on failure
    private boolean receiveDestination() {
        rudolphMessage = myAgent.blockingReceive(MessageTemplate.MatchConversationId("reindeer"));
        String text = rudolphMessage.getContent();
        System.out.println("Rudolph says: " + text);
        if (rudolphMessage.getPerformative() != ACLMessage.INFORM) {
            return false;
        }
        // e.g. "REINDEER id=1 x=20 y=58"
        targetKind = text.split(" ")[0];
        targetId = valueOf(text, "id");
        target = new Position(valueOf(text, "x"), valueOf(text, "y"));
        movesAtStart = moves;
        return true;
    }

    // At the cabin: reports the delivery to Santa, in the same conversation as his acceptance
    private void reportDelivery() {
        String report = askElf("Bro I am at the cabin with all the reindeer. En Plan");
        ACLMessage request = santaMessage.createReply(ACLMessage.REQUEST);
        request.setContent(report);
        MissionView.send(myAgent, request);
        System.out.println("Searcher reported: " + report);

        santaMessage = myAgent.blockingReceive(MessageTemplate.MatchConversationId("rescue-mission"));
        // "HoHoHo!" has no expressions, so it is understood without the elf
        if (santaMessage.getContent().equals("HoHoHo!")) {
            System.out.println("Santa says: HoHoHo! Mission complete");
        } else {
            System.out.println("Santa says: " + askElf(santaMessage.getContent()));
        }
    }

    // ===== Helpers =====

    // Asks the elf to translate a text, returns null if the elf did not understand
    private String askElf(String text) {
        // A new conversation id for each translation, so two answers never get mixed
        translations++;
        String conversationId = "translation-" + translations;

        ACLMessage request = new ACLMessage(ACLMessage.REQUEST);
        request.addReceiver(new AID("elf", AID.ISLOCALNAME));
        request.setConversationId(conversationId);
        request.setContent(text);
        MissionView.send(myAgent, request);

        ACLMessage answer = myAgent.blockingReceive(MessageTemplate.MatchConversationId(conversationId));
        if (answer.getPerformative() == ACLMessage.INFORM) {
            return answer.getContent();
        }
        System.out.println("The elf did not understand: " + text);
        return null;
    }

    // Reads a number from Rudolph's message, e.g. valueOf("REINDEER id=1 x=20 y=58", "x") -> 20
    private int valueOf(String text, String key) {
        return Integer.parseInt(text.replaceAll(".* " + key + "=(\\d+).*", "$1"));
    }

    private void finish() {
        finished = true;
        myAgent.doDelete();
    }

    @Override
    public boolean done() {
        return finished;
    }
}
