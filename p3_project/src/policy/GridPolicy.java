package policy;

import java.util.*;

public class GridPolicy {
    /*
    A* from the current position to the target over the known map (from P2).
    Unknown cells are assumed free, blocked cells are never entered.
    The agent replans at every step and only takes the first move of the path,
    so the path changes as the bumpers reveal new obstacles.
    Only change from P2: cells with negative coordinates are skipped, since the grid starts at 0.
    */

    // Action codes sent to DBA Lab
    public static final String ACTION_NORTH = "grid.move.north";
    public static final String ACTION_EAST = "grid.move.east";
    public static final String ACTION_SOUTH = "grid.move.south";
    public static final String ACTION_WEST = "grid.move.west";

    // Last path found by decide(), from the current position to the target. Only kept to display it
    private List<Position> lastPath = new ArrayList<>();

    // Returns the action code of the first move of the shortest path known so far
    public String decide(Position current, Position target, Map<Position, Boolean> known) {
        // Ties on f: prefer the node closest to the target (smallest h), so A* heads straight
        // for the target instead of filling the whole rectangle between start and target
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingInt(Node::f).thenComparingInt(Node::h));
        Node currentAstarNode = new Node(current, 0, manhattan(current, target), null);
        Set<Position> closed = new HashSet<>();

        while (!currentAstarNode.position().equals(target)) {
            // add the current position to closed/visited nodes
            closed.add(currentAstarNode.position());

            // add all the free neighbours into the priority queue
            for (Position p : getNeighbours(currentAstarNode.position(), known)) {
                if (closed.contains(p)) continue;
                open.add(new Node(p, currentAstarNode.g() + 1, manhattan(p, target), currentAstarNode));
            }

            // take the best node that has not been visited yet
            try {
                do {
                    currentAstarNode = open.remove();
                } while (closed.contains(currentAstarNode.position()));
            } catch (NoSuchElementException e) {
                throw new NoSuchElementException("No path from: " + current + " to: " + target);
            }
        }
        // the target has been reached: keep the whole path for the display
        lastPath = new ArrayList<>();
        for (Node n = currentAstarNode; n != null; n = n.parent()) {
            lastPath.add(n.position());
        }
        Collections.reverse(lastPath);

        // follow the parents back and return the first move
        return firstAction(currentAstarNode);
    }

    public List<Position> getLastPath() {
        return lastPath;
    }

    // Heuristic h(n)
    private int manhattan(Position a, Position b) {
        return Math.abs(a.x() - b.x()) + Math.abs(a.y() - b.y());
    }

    // The 4 adjacent cells, without the blocked ones and those outside the grid
    private List<Position> getNeighbours(Position p, Map<Position, Boolean> known) {
        List<Position> result = new ArrayList<>(4);
        Position[] positions = new Position[]{p.move(0, -1),
                p.move(1, 0),
                p.move(0, 1),
                p.move(-1, 0)};
        for (Position next : positions) {
            if (next.x() < 0 || next.y() < 0) continue;
            // Adds the neighbour if it has not been discovered yet or if it is free
            if (!known.containsKey(next) || !known.get(next)) {
                result.add(next);
            }
        }
        return result;
    }

    // Follows the parents back to the start and converts the first move into an action code
    private String firstAction(Node goal) {
        Node step = goal;
        while (step.parent().parent() != null) {
            step = step.parent();
        }
        int dx = step.position().x() - step.parent().position().x();
        int dy = step.position().y() - step.parent().position().y();
        if (dy == -1) return ACTION_NORTH;
        if (dx == 1) return ACTION_EAST;
        if (dy == 1) return ACTION_SOUTH;
        return ACTION_WEST;
    }
}
