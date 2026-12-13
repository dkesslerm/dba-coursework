package agents.Rudolph;

import jade.core.Agent;

public class RudolphAgent extends Agent {
    /*
        Rudolph: gets the objectives from DBA Lab and guides the search agent.
    */

    @Override
    protected void setup() {
        RudolphEnvironment env;
        try {
            env = new RudolphEnvironment();   // no run yet: the search agent will give the runId
        } catch (Exception e) {
            System.out.println("Rudolph setup error : " + e.getMessage());
            doDelete();
            return;
        }
        System.out.println("Rudolph ready");
        addBehaviour(new RudolphBehaviour(this, env));
    }
}