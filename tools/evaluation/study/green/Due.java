final class Due {
    static boolean ready(long due, long today) {
        return due >= 0 && due <= today;
    }
}
