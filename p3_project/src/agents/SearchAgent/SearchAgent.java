package agents.SearchAgent;

import gui.MissionView;
import jade.core.Agent;
import policy.GridPolicy;

public class SearchAgent extends Agent {
    /*
        The search agent: volunteers to Santa through the elf, gets the destinations
        from Rudolph and navigates to them with the A* policy from P2.
    */

    @Override
    protected void setup() {
        SearchAgentEnvironment env;
        try {
            env = new SearchAgentEnvironment();   // no run yet: Santa will give the runId
        } catch (Exception e) {
            System.out.println("Searcher setup error : " + e.getMessage());
            doDelete();
            return;
        }
        System.out.println("Searcher ready");
        // Debug window: known grid, planned path and sequence diagram
        addBehaviour(new SearchAgentBehaviour(this, env, new GridPolicy(), MissionView.grid()));
    }
}
