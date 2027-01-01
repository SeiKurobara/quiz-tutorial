final class Due {
    static boolean ready(long due, long today) {
        return today > due;
    }
}
