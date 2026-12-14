package agents.Elf;

import gui.MissionView;
import jade.core.Agent;
import jade.core.behaviours.CyclicBehaviour;
import jade.lang.acl.ACLMessage;

public class ElfBehaviour extends CyclicBehaviour {
    /*
        Waits for a translation request, translates it and replies.
    */

    public ElfBehaviour(Agent agent) {
        super(agent);
    }

    @Override
    public void action() {
        // No filter needed: only the search agent writes to the elf
        ACLMessage msg = myAgent.blockingReceive();
        System.out.println("Elf received: " + msg.getContent());

        // Translate the message only if it is a REQUEST
        String translation = null;
        if (msg.getPerformative() == ACLMessage.REQUEST) {
            translation = translate(msg.getContent());
        }

        // Always answer, so the search agent never stays blocked.
        // createReply() sends it back to the sender, in the same conversation
        ACLMessage reply;
        if (translation != null) {
            reply = msg.createReply(ACLMessage.INFORM);
            reply.setContent(translation);
        } else {
            reply = msg.createReply(ACLMessage.NOT_UNDERSTOOD);
            reply.setContent(msg.getContent());
        }
        MissionView.send(myAgent, reply);
        System.out.println("Elf answered: " + reply.getContent());
    }

    // Translates between Santa's language and Gen Z.
    // Only the expressions change, the body (runId, ids...) is kept as it is
    private String translate(String text) {
        if (text == null) {
            return null;
        }

        // Gen Z -> Santa
        if (text.startsWith("Bro ") && text.endsWith(" En Plan")) {
            String body = text.substring("Bro ".length(), text.length() - " En Plan".length());
            return "Rakas Joulupukki " + body + " Kiitos";
        }

        // Santa -> Gen Z
        if (text.startsWith("Hyvää joulua ") && text.endsWith(" Nähdään pian")) {
            String body = text.substring("Hyvää joulua ".length(), text.length() - " Nähdään pian".length());
            return "Bro " + body + " En Plan";
        }

        return null;
    }
}