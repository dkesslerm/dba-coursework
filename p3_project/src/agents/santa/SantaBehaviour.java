package agents.santa;

import gui.MissionView;
import jade.core.behaviours.Behaviour;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;

public class SantaBehaviour extends Behaviour {
    /*
        Step 0: waits for a volunteer (PROPOSE), creates the run and validates it.
        Step 1: waits for the delivery report (REQUEST) and asks DBA Lab to check it.
    */

    private final SantaEnvironment env;
    private int step = 0;
    private boolean finished = false;

    // The volunteer's proposal, kept to answer in the same conversation
    private ACLMessage proposal;

    public SantaBehaviour(SantaEnvironment env) {
        this.env = env;
    }

    @Override
    public void action() {
        try {
            switch (step) {
                case 0 -> waitForVolunteer();
                case 1 -> waitForDelivery();
            }
        } catch (Exception e) {
            System.out.println("Santa error : " + e.getMessage());
            // Tell the search agent, so it does not wait until the run expires
            if (proposal != null) {
                ACLMessage reply = proposal.createReply(ACLMessage.FAILURE);
                reply.setContent("Hyvää joulua Error " + e.getMessage() + ". Nähdään pian");
                MissionView.send(myAgent, reply);
            }
            finish();
        }
    }

    // Step 0: a volunteer proposes, Santa asks DBA Lab whether it is on the nice list
    private void waitForVolunteer() throws Exception {
        proposal = myAgent.blockingReceive(MessageTemplate.MatchPerformative(ACLMessage.PROPOSE));
        System.out.println("Santa received: " + proposal.getContent());

        if (!isSantaLanguage(proposal.getContent())) {
            ACLMessage reply = proposal.createReply(ACLMessage.NOT_UNDERSTOOD);
            reply.setContent(proposal.getContent());
            MissionView.send(myAgent, reply);
            return;   // stays at step 0
        }

        // The run is created only now, when a volunteer is here.
        // The validation is a random draw: if it is rejected, the run fails
        env.start();
        if (env.validate()) {
            ACLMessage reply = proposal.createReply(ACLMessage.ACCEPT_PROPOSAL);
            reply.setContent("Hyvää joulua Accepted runId=" + env.getRunId() + ". Nähdään pian");
            MissionView.send(myAgent, reply);
            System.out.println("Santa answered: " + reply.getContent());
            step = 1;
        } else {
            ACLMessage reply = proposal.createReply(ACLMessage.REJECT_PROPOSAL);
            reply.setContent("Hyvää joulua Rejected " + env.getLastReason() + ". Nähdään pian");
            MissionView.send(myAgent, reply);
            System.out.println("Santa answered: " + reply.getContent());
            finish();
        }
    }

    // Step 1: the search agent says it is at the cabin, Santa asks DBA Lab to check it
    private void waitForDelivery() throws Exception {
        // Same conversation as the proposal ("rescue-mission")
        ACLMessage msg = myAgent.blockingReceive(
                MessageTemplate.MatchConversationId(proposal.getConversationId()));
        System.out.println("Santa received: " + msg.getContent());

        // The search agent had a problem: nothing more will come, so Santa ends and closes the run
        if (msg.getPerformative() == ACLMessage.CANCEL) {
            System.out.println("Santa: the mission was cancelled");
            finish();   // takeDown will close the run if it is still active
            return;
        }

        if (msg.getPerformative() != ACLMessage.REQUEST || !isSantaLanguage(msg.getContent())) {
            ACLMessage reply = msg.createReply(ACLMessage.NOT_UNDERSTOOD);
            reply.setContent(msg.getContent());
            MissionView.send(myAgent, reply);
            return;   // stays at step 1
        }

        ACLMessage reply;
        if (env.deliver()) {
            reply = msg.createReply(ACLMessage.INFORM);
            reply.setContent("HoHoHo!");
        } else {
            reply = msg.createReply(ACLMessage.FAILURE);
            reply.setContent("Hyvää joulua Delivery failed " + env.getLastReason() + ". Nähdään pian");
        }
        MissionView.send(myAgent, reply);
        System.out.println("Santa answered: " + reply.getContent());
        finish();
    }

    // Santa only understands messages written in his language
    private boolean isSantaLanguage(String text) {
        return text != null && text.startsWith("Rakas Joulupukki ") && text.endsWith(" Kiitos");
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
