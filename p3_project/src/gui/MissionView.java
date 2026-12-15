package gui;

import jade.core.AID;
import jade.core.Agent;
import jade.lang.acl.ACLMessage;
import java.util.Iterator;
import javax.swing.*;

public class MissionView {
    /*
        One debug window shared by the 4 agents (they all run in the same JVM):
        the search agent's grid on the left, the sequence diagram on the right.
        It is created the first time an agent uses it.
    */

    private static GridView grid;
    private static SequenceView sequence;

    private static synchronized void open() {
        if (grid != null) return;
        grid = new GridView();
        sequence = new SequenceView();
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, grid, new JScrollPane(sequence));
        split.setDividerLocation(700);

        JFrame frame = new JFrame("Grid rescue");
        // Closing the window must not stop JADE
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.add(split);
        frame.setSize(1600, 840);
        frame.setVisible(true);
    }

    // The grid panel, updated by the search agent
    public static GridView grid() {
        open();
        return grid;
    }

    // Sends a JADE message and draws it: use it instead of agent.send(msg)
    public static void send(Agent agent, ACLMessage msg) {
        agent.send(msg);
        open();
        String label = ACLMessage.getPerformative(msg.getPerformative()) + ": " + msg.getContent();
        Iterator<?> receivers = msg.getAllReceiver();
        while (receivers.hasNext()) {
            sequence.add(agent.getLocalName(), ((AID) receivers.next()).getLocalName(), label, SequenceView.Kind.MESSAGE);
        }
    }

    // An agent sends a mission action to DBA Lab
    public static void action(String agent, String label) {
        open();
        sequence.add(agent, "DBA Lab", label, SequenceView.Kind.ACTION);
    }

    // An agent reads a sensor
    public static void sensor(String agent, String label) {
        open();
        sequence.add(agent, "DBA Lab", label, SequenceView.Kind.SENSOR);
    }

    // DBA Lab answers an action or a sensor read (dashed)
    public static void answer(String agent, String label) {
        open();
        sequence.add("DBA Lab", agent, label, SequenceView.Kind.ANSWER);
    }

    // The search agent is moving: one arrow per destination, its label is updated at each move
    public static void moving(String agent, String label) {
        open();
        sequence.addOrUpdate(agent, "DBA Lab", label, SequenceView.Kind.MOVE);
    }
}
