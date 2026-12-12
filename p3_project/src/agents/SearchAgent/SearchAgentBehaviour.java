package agents.SearchAgent;

import jade.core.AID;
import jade.core.Agent;
import jade.core.behaviours.OneShotBehaviour;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;

public class SearchAgentBehaviour extends OneShotBehaviour {
    /*
        Volunteers to Santa through the elf, then (test only) reports the delivery
        right away to check the whole conversation with Santa.
    */

    private int translations = 0;

    // Santa's last message, kept to answer him in the same conversation
    private ACLMessage santaMessage;
    private String runId;

    public SearchAgentBehaviour(Agent agent) {
        super(agent);
    }

    @Override
    public void action() {
        // 1. Volunteer: translate, then propose to Santa
        String proposal = askElf("Bro I volunteer. En Plan");
        if (proposal == null) {
            myAgent.doDelete();
            return;
        }
        ACLMessage propose = new ACLMessage(ACLMessage.PROPOSE);
        propose.addReceiver(new AID("santa", AID.ISLOCALNAME));
        propose.setConversationId("rescue-mission");
        propose.setContent(proposal);
        myAgent.send(propose);
        System.out.println("Searcher proposed: " + proposal);

        // 2. Santa's answer, translated before acting on it
        santaMessage = myAgent.blockingReceive(MessageTemplate.MatchConversationId("rescue-mission"));
        String answer = askElf(santaMessage.getContent());
        System.out.println("Santa says: " + answer);

        if (santaMessage.getPerformative() != ACLMessage.ACCEPT_PROPOSAL || answer == null) {
            System.out.println("Not accepted, end of the mission");
            myAgent.doDelete();
            return;
        }
        runId = answer.replaceAll(".*runId=(\\d+).*", "$1");
        System.out.println("Searcher got runId = " + runId);

        // 3. Test only: report the delivery right away
        String report = askElf("Bro I am at the cabin with the reindeer. En Plan");
        ACLMessage request = santaMessage.createReply(ACLMessage.REQUEST);
        request.setContent(report);
        myAgent.send(request);
        System.out.println("Searcher reported: " + report);

        // 4. Santa's final answer: HoHoHo! is understood directly, the rest is translated
        santaMessage = myAgent.blockingReceive(MessageTemplate.MatchConversationId("rescue-mission"));
        if (santaMessage.getContent().equals("HoHoHo!")) {
            System.out.println("Santa says: HoHoHo!");
        } else {
            System.out.println("Santa says: " + askElf(santaMessage.getContent()));
        }
        myAgent.doDelete();
    }

    // Asks the elf to translate a text, returns null if the elf did not understand
    private String askElf(String text) {
        translations++;
        String conversationId = "translation-" + translations;

        ACLMessage request = new ACLMessage(ACLMessage.REQUEST);
        request.addReceiver(new AID("elf", AID.ISLOCALNAME));
        request.setConversationId(conversationId);
        request.setContent(text);
        myAgent.send(request);

        ACLMessage answer = myAgent.blockingReceive(MessageTemplate.MatchConversationId(conversationId));
        if (answer.getPerformative() == ACLMessage.INFORM) {
            return answer.getContent();
        }
        System.out.println("The elf did not understand: " + text);
        return null;
    }
}