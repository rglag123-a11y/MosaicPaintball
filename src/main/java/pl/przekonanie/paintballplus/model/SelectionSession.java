package pl.przekonanie.paintballplus.model;

import org.bukkit.Location;

public final class SelectionSession {
    private final SelectionType type;
    private Location pos1;
    private Location pos2;

    public SelectionSession(SelectionType type) {
        this.type = type;
    }

    public SelectionType type() { return type; }
    public Location pos1() { return pos1 == null ? null : pos1.clone(); }
    public Location pos2() { return pos2 == null ? null : pos2.clone(); }
    public void pos1(Location pos1) { this.pos1 = pos1 == null ? null : pos1.clone(); }
    public void pos2(Location pos2) { this.pos2 = pos2 == null ? null : pos2.clone(); }
    public boolean complete() { return pos1 != null && pos2 != null; }
    public Cuboid cuboid() { return complete() ? Cuboid.of(pos1, pos2) : null; }
}
