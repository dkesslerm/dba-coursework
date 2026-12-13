package policy;

/**
 * A position in the grid defined by an x and y coordinate (copied from P2).
 * Used for the agent position, the targets and the keys of the known map.
 * x = column counted from the left, y = row counted from the top. Both start at 0.
 */
public record Position(int x, int y) {

    // Returns the position after moving; this object is not changed
    public Position move(int xDirection, int yDirection) {
        return new Position(x + xDirection, y + yDirection);
    }

    @Override
    public String toString() {
        return "(" + x + ", " + y + ")";
    }
}
