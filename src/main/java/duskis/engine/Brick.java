package duskis.engine;

public final class Brick {
    public final double x;
    public final double y;
    public final double width;
    public final double height;
    public final int row;
    public final int column;
    public final int points;
    public boolean alive = true;

    public Brick(double x, double y, double width, double height, int row, int column, int points) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.row = row;
        this.column = column;
        this.points = points;
    }
}
