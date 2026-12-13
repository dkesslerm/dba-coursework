package agents.Rudolph;

// The active objective read from DBA Lab: a reindeer, the cabin, or NONE before FIRST
public record Objective(String kind, int id, int x, int y) {

    // Text sent to the search agent, e.g. "REINDEER id=1 x=12 y=40"
    public String toMessage() {
        return kind + " id=" + id + " x=" + x + " y=" + y;
    }
}