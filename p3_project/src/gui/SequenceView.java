package gui;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

public class SequenceView extends JPanel {
    /*
        Live sequence diagram: one vertical line per participant, one arrow per event.
        Each kind of event has its own colour (see the legend at the top).
        Only displays, never decides anything.
    */

    // The kinds of events, with their colour and their name in the legend
    public enum Kind {
        MESSAGE("JADE message", Color.BLACK),   // coloured by performative, see PERFORMATIVES
        ACTION("DBA Lab action", new Color(140, 40, 170)),
        SENSOR("Sensor read", new Color(0, 140, 140)),
        ANSWER("DBA Lab answer", new Color(110, 110, 110)),
        MOVE("Moving", new Color(230, 120, 0));

        final String legend;
        final Color colour;

        Kind(String legend, Color colour) {
            this.legend = legend;
            this.colour = colour;
        }
    }

    // One colour per performative for the JADE messages (names as JADE writes them)
    private static final String[] PERFORMATIVES = {"REQUEST", "INFORM", "PROPOSE", "ACCEPT-PROPOSAL",
            "REJECT-PROPOSAL", "FAILURE", "NOT-UNDERSTOOD"};
    private static final Color[] PERFORMATIVE_COLOURS = {new Color(30, 90, 210), new Color(120, 80, 30),
            new Color(210, 0, 150), new Color(0, 150, 0), new Color(220, 0, 0), new Color(130, 0, 0),
            new Color(200, 160, 0)};

    // Participants, from left to right (the names used in the jade.Boot command)
    private static final String[] LIFELINES = {"searcher", "elf", "santa", "rudolph", "DBA Lab"};
    private static final int COLUMN = 170;
    private static final int ROW = 28;
    private static final int TOP = 85;

    private record Event(String from, String to, String label, Kind kind) {}

    private final List<Event> events = new ArrayList<>();

    public SequenceView() {
        setBackground(Color.WHITE);
    }

    // Adds one arrow and scrolls to it. Called by any agent thread
    public synchronized void add(String from, String to, String label, Kind kind) {
        events.add(new Event(from, to, label, kind));
        refresh();
    }

    // Changes the label of the last arrow if it is the same kind from the same agent,
    // otherwise adds a new one. Used for the moves: one arrow per destination, not per move
    public synchronized void addOrUpdate(String from, String to, String label, Kind kind) {
        if (!events.isEmpty()) {
            Event last = events.get(events.size() - 1);
            if (last.kind() == kind && last.from().equals(from)) {
                events.set(events.size() - 1, new Event(from, to, label, kind));
                repaint();
                return;
            }
        }
        add(from, to, label, kind);
    }

    private void refresh() {
        int height = TOP + (events.size() + 1) * ROW;
        SwingUtilities.invokeLater(() -> {
            setPreferredSize(new Dimension(COLUMN * LIFELINES.length, height));
            revalidate();
            scrollRectToVisible(new Rectangle(0, height - ROW, 1, ROW));
            repaint();
        });
    }

    @Override
    protected synchronized void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int bottom = Math.max(getHeight(), TOP + (events.size() + 1) * ROW);
        Stroke solid = new BasicStroke(1.5f);
        Stroke thick = new BasicStroke(3f);
        Stroke dotted = new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{4f, 4f}, 0f);

        // Lifelines: a box with the name, then a vertical dotted line
        for (int i = 0; i < LIFELINES.length; i++) {
            int x = centre(i);
            g2.setColor(Color.GRAY);
            g2.setStroke(dotted);
            g2.drawLine(x, TOP - 10, x, bottom);
            g2.setStroke(solid);
            g2.setColor(new Color(230, 238, 255));
            g2.fillRect(x - 50, 8, 100, 24);
            g2.setColor(Color.BLACK);
            g2.drawRect(x - 50, 8, 100, 24);
            g2.drawString(LIFELINES[i], x - g2.getFontMetrics().stringWidth(LIFELINES[i]) / 2, 25);
        }

        // Legend under the boxes: the performatives, then the DBA Lab events
        int lx = 10;
        for (int i = 0; i < PERFORMATIVES.length; i++) {
            lx = legend(g2, lx, 40, PERFORMATIVES[i], PERFORMATIVE_COLOURS[i]);
        }
        lx = 10;
        for (Kind kind : Kind.values()) {
            if (kind != Kind.MESSAGE) lx = legend(g2, lx, 60, kind.legend, kind.colour);
        }

        // Arrows, one row each, with the label just above the line
        for (int row = 0; row < events.size(); row++) {
            Event e = events.get(row);
            int y = TOP + (row + 1) * ROW;
            int x1 = centre(indexOf(e.from()));
            int x2 = centre(indexOf(e.to()));
            g2.setColor(colourOf(e));
            g2.setStroke(e.kind() == Kind.ANSWER ? dotted : e.kind() == Kind.MOVE ? thick : solid);
            g2.drawLine(x1, y, x2, y);
            g2.setStroke(solid);
            int dir = x2 > x1 ? -1 : 1;
            g2.fillPolygon(new int[]{x2, x2 + 8 * dir, x2 + 8 * dir}, new int[]{y, y - 4, y + 4}, 3);
            g2.drawString(e.label(), Math.min(x1, x2) + 6, y - 4);
        }
    }

    // One entry of the legend: a coloured square and its name. Returns where the next one starts
    private int legend(Graphics2D g2, int x, int y, String name, Color colour) {
        g2.setColor(colour);
        g2.fillRect(x, y, 12, 12);
        g2.setColor(Color.BLACK);
        g2.drawString(name, x + 16, y + 11);
        return x + 16 + g2.getFontMetrics().stringWidth(name) + 18;
    }

    // Messages: the colour of their performative (the label starts with it). Others: the colour of their kind
    private Color colourOf(Event e) {
        if (e.kind() == Kind.MESSAGE) {
            for (int i = 0; i < PERFORMATIVES.length; i++) {
                if (e.label().startsWith(PERFORMATIVES[i] + ":")) return PERFORMATIVE_COLOURS[i];
            }
        }
        return e.kind().colour;
    }

    private int centre(int index) {
        return COLUMN / 2 + index * COLUMN;
    }

    // Unknown names go on the DBA Lab column, so nothing is lost
    private int indexOf(String name) {
        for (int i = 0; i < LIFELINES.length; i++) {
            if (LIFELINES[i].equals(name)) return i;
        }
        return LIFELINES.length - 1;
    }
}
