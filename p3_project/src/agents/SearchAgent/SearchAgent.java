package agents.SearchAgent;

import jade.core.Agent;

public class SearchAgent extends Agent {
    /*
        The search agent. For now it only tests the translations with the elf.
    */

    @Override
    protected void setup() {
        System.out.println("Searcher ready");
        addBehaviour(new SearchAgentBehaviour(this));
    }
}