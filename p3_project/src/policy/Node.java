package policy;

// One node of the A* search (copied from P2): g = steps from the start, h = estimate to the target
public record Node(Position position, int g, int h, Node parent) {
    int f() {
        return g + h;
    }
}
