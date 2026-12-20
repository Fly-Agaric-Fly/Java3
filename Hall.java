import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class Hall {
    public static final int ROWS = 6, SEATS = 10, LIMIT = 15;
    public static final int MAX_PER_PURCHASE = 10;

    public static class Booking {
        public final String user;
        public final int row, first, count;
        public final List<int[]> seats;
        private int left;
        private boolean paid;

        private Booking(String user, int row, int first, int count, int limit) {
            this.user = user;
            this.row = row; this.first = first; this.count = count;
            this.left = limit;
            this.seats = new ArrayList<>();
            for (int i = first; i < first + count; i++) this.seats.add(new int[]{row, i});
        }

        private Booking(String user, List<int[]> requested, int limit) {
            this.user = user;
            this.seats = new ArrayList<>(requested);
            this.count = requested.size();
            int[] f = requested.get(0);
            this.row = f[0]; this.first = f[1];
            this.left = limit;
        }

        public String description() {
            TreeMap<Integer, List<Integer>> byRow = new TreeMap<>();
            for (int[] s : seats) byRow.computeIfAbsent(s[0], k -> new ArrayList<>()).add(s[1]);
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<Integer, List<Integer>> e : byRow.entrySet()) {
                List<Integer> ss = e.getValue();
                Collections.sort(ss);
                if (sb.length() > 0) sb.append("; ");
                sb.append("Ряд ").append(e.getKey()).append(" · ");
                if (ss.size() == 1) sb.append("место ").append(ss.get(0));
                else sb.append("места ").append(formatSeats(ss));
            }
            return sb.toString();
        }

        private static String formatSeats(List<Integer> ss) {
            StringBuilder res = new StringBuilder();
            int start = ss.get(0), prev = ss.get(0);
            for (int i = 1; i < ss.size(); i++) {
                int cur = ss.get(i);
                if (cur == prev + 1) {
                    prev = cur;
                } else {
                    if (res.length() > 0) res.append(", ");
                    appendRange(res, start, prev);
                    start = prev = cur;
                }
            }
            if (res.length() > 0) res.append(", ");
            appendRange(res, start, prev);
            return res.toString();
        }

        private static void appendRange(StringBuilder sb, int a, int b) {
            if (a == b) sb.append(a);
            else sb.append(a).append("–").append(b);
        }
    }

    private final Booking[][] seats = new Booking[ROWS + 1][SEATS + 1];
    private final ArrayList<Booking> active = new ArrayList<>();
    private final ArrayList<String> events = new ArrayList<>();
    private int reserved, rejected, expired, paid, tickets;

    public synchronized Booking reserve(String user, int row, int first, int count) {
        return reserve(user, row, first, count, LIMIT);
    }

    public synchronized Booking reserve(String user, int row, int first, int count, int limit) {
        if (row < 1 || row > ROWS || first < 1 || first > SEATS
                || count < 1 || count > SEATS - first + 1) {
            rejected++;
            events.add(user + " · неверный диапазон");
            return null;
        }
        for (int i = first; i < first + count; i++) {
            if (seats[row][i] != null) {
                rejected++;
                events.add(user + " · отказ, занято " + row + "/" + i);
                return null;
            }
        }
        Booking booking = new Booking(user, row, first, count, limit);
        for (int[] s : booking.seats) seats[s[0]][s[1]] = booking;
        active.add(booking);
        reserved++;
        events.add(user + " · бронь " + booking.description() + " (" + count + " шт.)");
        return booking;
    }

    public synchronized Booking reserveSeats(String user, List<int[]> requested) {
        return reserveSeats(user, requested, LIMIT);
    }

    public synchronized Booking reserveSeats(String user, List<int[]> requested, int limit) {
        if (requested == null || requested.isEmpty() || requested.size() > MAX_PER_PURCHASE) {
            rejected++;
            events.add(user + " · неверное число мест");
            return null;
        }
        Set<String> seen = new HashSet<>();
        for (int[] s : requested) {
            if (s == null || s.length != 2 || s[0] < 1 || s[0] > ROWS || s[1] < 1 || s[1] > SEATS) {
                rejected++;
                events.add(user + " · неверное место");
                return null;
            }
            if (!seen.add(s[0] + "," + s[1])) {
                rejected++;
                events.add(user + " · дубликат места " + s[0] + "/" + s[1]);
                return null;
            }
            if (seats[s[0]][s[1]] != null) {
                rejected++;
                events.add(user + " · отказ, занято " + s[0] + "/" + s[1]);
                return null;
            }
        }
        Booking booking = new Booking(user, requested, limit);
        for (int[] s : booking.seats) seats[s[0]][s[1]] = booking;
        active.add(booking);
        reserved++;
        events.add(user + " · бронь " + booking.description() + " (" + booking.count + " шт.)");
        return booking;
    }

    public synchronized boolean pay(Booking booking) {
        if (!active.remove(booking)) return false;
        booking.paid = true;
        paid++;
        tickets += booking.count;
        events.add(booking.user + " · оплачено " + booking.count + " бил.");
        return true;
    }

    public synchronized void tick() {
        for (int k = active.size() - 1; k >= 0; k--) {
            Booking booking = active.get(k);
            booking.left--;
            if (booking.left == 0) {
                for (int[] s : booking.seats) seats[s[0]][s[1]] = null;
                active.remove(k);
                expired++;
                events.add(booking.user + " · время истекло");
            }
        }
    }

    public Thread startClock() {
        Thread clock = new Thread(() -> {
            try {
                while (true) {
                    Thread.sleep(1000);
                    tick();
                }
            } catch (InterruptedException e) {
                return;
            }
        });
        clock.setDaemon(true);
        clock.start();
        return clock;
    }

    public synchronized Booking at(int row, int seat) { return seats[row][seat]; }
    public synchronized boolean isPaid(Booking b) { return b != null && b.paid; }
    public synchronized int remaining(Booking b) { return active.contains(b) ? b.left : 0; }
    public synchronized int reserved() { return reserved; }
    public synchronized int rejected() { return rejected; }
    public synchronized int expired() { return expired; }
    public synchronized int paid() { return paid; }
    public synchronized int tickets() { return tickets; }
    public synchronized int pending() { return active.size(); }
    public synchronized ArrayList<String> history() { return new ArrayList<>(events); }
}