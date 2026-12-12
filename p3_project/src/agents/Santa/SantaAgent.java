package agents.Santa;

import jade.core.Agent;

public class SantaAgent extends Agent {
    /*
        Santa: waits for a volunteer, creates the run and validates it,
        then checks the delivery at the end of the mission.
    */

    private SantaEnvironment env;

    @Override
    protected void setup() {
        try {
            env = new SantaEnvironment();   // no run yet: it starts when a volunteer arrives
        } catch (Exception e) {
            System.out.println("Santa setup error : " + e.getMessage());
            doDelete();
            return;
        }
        System.out.println("Santa ready");
        addBehaviour(new SantaBehaviour(this, env));
    }

    // Closes the run if Santa ends while it is still active (e.g. after an error)
    @Override
    protected void takeDown() {
        if (env != null) {
            try {
                env.close();
            } catch (Exception e) {
                System.out.println("Could not close the run : " + e.getMessage());
            }
        }
    }
}