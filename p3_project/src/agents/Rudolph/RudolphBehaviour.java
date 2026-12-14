package agents.Rudolph;

import gui.MissionView;
import jade.core.Agent;
import jade.core.behaviours.Behaviour;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;

public class RudolphBehaviour extends Behaviour {
    /*
        Step 0: receives the runId, activates the first objective and sends it.
        Step 1: at each arrival, confirms the pickup and sends the next objective,
                until the cabin has been sent.
    */

    private final RudolphEnvironment env;
    private int step = 0;
    private boolean finished = false;

    // The search agent's last message, kept to answer in the same conversation
    private ACLMessage lastMessage;

    // The objective Rudolph sent last (the one to confirm)
    private Objective current;

    public RudolphBehaviour(Agent agent, RudolphEnvironment env) {
        super(agent);
        this.env = env;
    }

    @Override
    public void action() {
        try {
            switch (step) {
                case 0 -> waitForRunId();
                case 1 -> waitForArrival();
            }
        } catch (Exception e) {
            System.out.println("Rudolph error : " + e.getMessage());
            // Tell the search agent, so it does not wait until the run expires
            if (lastMessage != null) {
                ACLMessage reply = lastMessage.createReply(ACLMessage.FAILURE);
                reply.setContent("Error " + e.getMessage());
                MissionView.send(myAgent, reply);
            }
            finish();
        }
    }

    // Step 0: the search agent gives the runId, Rudolph activates the first objective
    private void waitForRunId() throws Exception {
        // Only a REQUEST can start the dialogue
        lastMessage = myAgent.blockingReceive(MessageTemplate.MatchPerformative(ACLMessage.REQUEST));
        System.out.println("Rudolph received: " + lastMessage.getContent());

        String text = lastMessage.getContent();
        if (text == null || !text.startsWith("runId=")) {
            ACLMessage reply = lastMessage.createReply(ACLMessage.NOT_UNDERSTOOD);
            reply.setContent(text);
            MissionView.send(myAgent, reply);
            return;   // stays at step 0
        }

        // "runId=4839" -> "4839"
        env.join(text.substring("runId=".length()).trim());
        if (env.first()) {
            sendObjective();
            step = 1;
        } else {
            sendFailure("First objective failed " + env.getLastReason());
        }
    }

    // Step 1: the search agent is on the reindeer, Rudolph confirms it
    private void waitForArrival() throws Exception {
        // Same conversation as the runId message ("reindeer")
        lastMessage = myAgent.blockingReceive(
                MessageTemplate.MatchConversationId(lastMessage.getConversationId()));
        System.out.println("Rudolph received: " + lastMessage.getContent());

        if (lastMessage.getPerformative() != ACLMessage.REQUEST
                || !lastMessage.getContent().equals("arrived id=" + current.id())) {
            ACLMessage reply = lastMessage.createReply(ACLMessage.NOT_UNDERSTOOD);
            reply.setContent(lastMessage.getContent());
            MissionView.send(myAgent, reply);
            return;   // stays at step 1
        }

        // Rudolph confirms the id he sent himself, not one written by the search agent
        if (env.confirm(current.id())) {
            sendObjective();
            if (current.kind().equals("CABIN")) {
                finish();   // the cabin was the last objective: Rudolph's job is done
            }
        } else {
            sendFailure("Confirm failed " + env.getLastReason());
        }
    }

    // Reads the active objective and sends it to the search agent
    private void sendObjective() throws Exception {
        // After FIRST or CONFIRM, DBA Lab holds the new active objective
        current = env.readObjective();
        ACLMessage reply = lastMessage.createReply(ACLMessage.INFORM);
        reply.setContent(current.toMessage());
        MissionView.send(myAgent, reply);
        System.out.println("Rudolph sent: " + reply.getContent());
    }

    // Tells the search agent that a mission action failed, then stops
    private void sendFailure(String text) {
        ACLMessage reply = lastMessage.createReply(ACLMessage.FAILURE);
        reply.setContent(text);
        MissionView.send(myAgent, reply);
        System.out.println("Rudolph sent: " + text);
        finish();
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