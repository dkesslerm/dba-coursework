package gui;

import java.awt.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.*;
import policy.Position;

public class GridView extends JPanel {
    /*
        Left part of the debug window: what the search agent knows of the grid, updated at every move.
        Only displays, never decides anything.
        Only the part of the grid seen so far is drawn (the whole grid would be too big on M2/M3).

        Colours: light gray = unknown, white = free, black = wall, blue = cells walked,
        orange = path planned by A*, green = reindeer reached, red square = current target,
        red dot = search agent.
    */

    // Snapshot of the last update, written by the agent thread and read by the Swing thread
    private Map<Position, Boolean> known = new HashMap<>();
    private final List<Position> walked = new ArrayList<>();
    private final List<Position> reached = new ArrayList<>();
    private List<Position> path = new ArrayList<>();
    private Position agent;
    private Position target;
    private String info = "Waiting for the first move...";

    // Copying the map and drawing it at every move would slow the agent down on big maps,
    // so the window is refreshed at most every REFRESH_MS milliseconds
    private static final long REFRESH_MS = 100;
    private long lastRefresh = 0;

    // Called by the agent after each move. The map is copied so the agent can keep changing it
    public synchronized void update(Position agent, Position target, Map<Position, Boolean> known,
                                    List<Position> path, String info) {
        // The walked cells are always recorded, even when the window is not refreshed
        if (walked.isEmpty() || !walked.get(walked.size() - 1).equals(agent)) {
            walked.add(agent);
        }
        long now = System.currentTimeMillis();
        if (now - lastRefresh < REFRESH_MS) {
            return;
        }
        lastRefresh = now;
        this.agent = agent;
        this.target = target;
        this.known = new HashMap<>(known);
        this.path = new ArrayList<>(path);
        this.info = info;
        repaint();
    }

    // Called when a reindeer is confirmed, to keep it on the map
    public synchronized void addReached(Position reindeer) {
        reached.add(reindeer);
        repaint();
    }

    @Override
    protected synchronized void paintComponent(Graphics g) {
        super.paintComponent(g);
        g.setColor(Color.BLACK);
        g.drawString(info, 10, 15);
        if (agent == null) return;

        // Area to draw: every cell we know about, plus the target, with a margin of 2 cells
        int minX = agent.x(), maxX = agent.x(), minY = agent.y(), maxY = agent.y();
        List<Position> all = new ArrayList<>(known.keySet());
        all.addAll(walked);
        all.addAll(reached);
        all.add(target);
        for (Position p : all) {
            minX = Math.min(minX, p.x());
            maxX = Math.max(maxX, p.x());
            minY = Math.min(minY, p.y());
            maxY = Math.max(maxY, p.y());
        }
        minX = Math.max(0, minX - 2);
        minY = Math.max(0, minY - 2);
        maxX += 2;
        maxY += 2;

        // Size of one cell so that the whole area fits in the panel (below the text line)
        int top = 25;
        double cell = Math.min((double) getWidth() / (maxX - minX + 1),
                               (double) (getHeight() - top) / (maxY - minY + 1));

        // Background: unknown cells
        g.setColor(Color.LIGHT_GRAY);
        g.fillRect(0, top, (int) Math.ceil(cell * (maxX - minX + 1)), (int) Math.ceil(cell * (maxY - minY + 1)));

        // Known cells
        for (Map.Entry<Position, Boolean> e : known.entrySet()) {
            g.setColor(e.getValue() ? Color.BLACK : Color.WHITE);
            fillCell(g, e.getKey(), minX, minY, cell, top);
        }
        g.setColor(new Color(120, 170, 255));
        for (Position p : walked) fillCell(g, p, minX, minY, cell, top);
        g.setColor(Color.ORANGE);
        for (Position p : path) fillCell(g, p, minX, minY, cell, top);
        g.setColor(new Color(0, 150, 0));
        for (Position p : reached) fillCell(g, p, minX, minY, cell, top);

        // Target and agent drawn a bit bigger, so they stay visible when the cells are tiny
        int size = Math.max(6, (int) cell);
        g.setColor(Color.RED);
        g.drawRect(screenX(target, minX, cell) - 1, screenY(target, minY, cell, top) - 1, size + 1, size + 1);
        g.fillOval(screenX(agent, minX, cell), screenY(agent, minY, cell, top), size, size);
    }

    private void fillCell(Graphics g, Position p, int minX, int minY, double cell, int top) {
        g.fillRect(screenX(p, minX, cell), screenY(p, minY, cell, top),
                   Math.max(1, (int) Math.ceil(cell)), Math.max(1, (int) Math.ceil(cell)));
    }

    private int screenX(Position p, int minX, double cell) {
        return (int) ((p.x() - minX) * cell);
    }

    // y counts from the top, like on the screen
    private int screenY(Position p, int minY, double cell, int top) {
        return top + (int) ((p.y() - minY) * cell);
    }
}
