import java.util.Scanner;

/** Fixed implementations. The only input is a bounded stream of integers. */
public final class RepairCheck {
    public static void main(String[] args) {
        var in = new Scanner(System.in);
        while (in.hasNextInt()) {
            int family = in.nextInt(), limit = in.nextInt();
            int a = in.nextInt(), b = in.nextInt(), c = in.nextInt(), d = in.nextInt();
            if (limit < 0 || limit > 1000) throw new IllegalArgumentException();
            for (int x = 0; x <= limit; x++) {
                int value = switch (family) {
                    case 0 -> a <= x && x <= b ? 1 : 0;
                    case 1 -> a + Math.floorDiv(x * b + c, d);
                    case 2 -> x < a ? b : c;
                    case 3 -> x == a || (b == 1 && x == a - 32) ? 1 : 0;
                    default -> throw new IllegalArgumentException();
                };
                System.out.println(value);
            }
        }
        if (in.hasNext()) throw new IllegalArgumentException();
    }
}
