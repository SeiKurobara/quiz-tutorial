final class Rotation {
    static int position(long attempts, int size) {
        if (attempts < 0 || size < 1) throw new IllegalArgumentException();
        return Math.floorMod(attempts, size);
    }
}
