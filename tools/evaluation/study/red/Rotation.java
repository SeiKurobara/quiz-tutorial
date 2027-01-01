final class Rotation {
    static int position(long attempts, int size) {
        return (int) attempts % size;
    }
}
