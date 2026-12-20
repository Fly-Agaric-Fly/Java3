import java.util.*;

// представление одного зрительного кинозала
public class Hall {
    public static final int ROWS = 6, SEATS = 10;
    public static final int LIMIT = 15;
    public static final int MAX_PER_PURCHASE = 10;

    // у всех мест одной брони одинаковый(общий) срок оплаты
    public static class Booking {
        public final String user;
        public final int row, first, count;
        public final List<int[]> seats;
        private int left;
        private boolean paid;

        private Booking(String user, List<int[]> places, int limit) {
            this.user = user;
            seats = new ArrayList<int[]>(places);
            row = seats.get(0)[0];
            first = seats.get(0)[1];
            count = seats.size();
            left = limit;
        }

        // группируем места по рядам для вывода в журнал
        public String description() {
            TreeMap<Integer, ArrayList<Integer>> rows = new TreeMap<Integer, ArrayList<Integer>>();
            for (int[] place : seats) {
                int row = place[0];
                if (!rows.containsKey(row)) rows.put(row, new ArrayList<Integer>());
                rows.get(row).add(place[1]);
            }

            StringBuilder result = new StringBuilder();
            for (int row : rows.keySet()) {
                ArrayList<Integer> numbers = rows.get(row);
                Collections.sort(numbers);
                if (result.length() > 0) result.append("; ");
                result.append("Ряд ").append(row).append(" · ");
                if (numbers.size() == 1) result.append("место ").append(numbers.get(0));
                else result.append("места ").append(formatSeats(numbers));
            }
            return result.toString();
        }

        // идущие подряд места в одном ряду записываем через тире
        private static String formatSeats(List<Integer> numbers) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < numbers.size(); i++) {
                int start = numbers.get(i);
                while (i + 1 < numbers.size() && numbers.get(i + 1) == numbers.get(i) + 1) {
                    i++;
                }
                int end = numbers.get(i);
                if (result.length() > 0) result.append(", ");
                result.append(start);
                if (end != start) result.append("–").append(end);
            }
            return result.toString();
        }
    }

    // нумерация рядов и мест
    private final Booking[][] seats = new Booking[ROWS + 1][SEATS + 1];
    private final ArrayList<Booking> active = new ArrayList<Booking>();
    private final ArrayList<String> events = new ArrayList<String>();
    private int reserved, rejected, expired, paid, tickets;

    // все свободные группы на момент начала запуска
    public synchronized ArrayList<int[]> freeGroups() {
        ArrayList<int[]> groups = new ArrayList<int[]>();
        for (int row = 1; row <= ROWS; row++) {
            for (int first = 1; first < SEATS; first++) {
                for (int count = 1; count <= 4 && first + count - 1 <= SEATS; count++) {
                    if (seats[row][first + count - 1] != null) break;
                    if (count >= 2) groups.add(new int[]{row, first, count});
                }
            }
        }
        return groups;
    }

    public synchronized void clear() {
        for (int row = 1; row <= ROWS; row++) {
            for (int seat = 1; seat <= SEATS; seat++) seats[row][seat] = null;
        }
        active.clear();
        events.clear();
        reserved = rejected = expired = paid = tickets = 0;
    }

    public synchronized Booking reserve(String user, int row, int first, int count) {
        return reserve(user, row, first, count, LIMIT);
    }

    // несколько мест подряд в одном ряду
    public synchronized Booking reserve(String user, int row, int first, int count, int limit) {
        if (row < 1 || row > ROWS || first < 1 || first > SEATS
                || count < 1 || count > SEATS - first + 1) {
            return reject(user, "неверный диапазон");
        }

        ArrayList<int[]> places = new ArrayList<int[]>();
        for (int i = first; i < first + count; i++) {
            places.add(new int[]{row, i});
        }
        return reserveSeats(user, places, limit);
    }

    public synchronized Booking reserveSeats(String user, List<int[]> places) {
        return reserveSeats(user, places, LIMIT);
    }

    public synchronized Booking reserveSeats(String user, List<int[]> places, int limit) {
        if (places == null || places.isEmpty() || places.size() > MAX_PER_PURCHASE) {
            return reject(user, "неверное число мест");
        }

        // сначала проверяем всю заявку и только потом занимаем места
        boolean[][] checked = new boolean[ROWS + 1][SEATS + 1];
        for (int[] place : places) {
            if (place == null || place.length != 2) return reject(user, "неверное место");
            int row = place[0], number = place[1];
            if (row < 1 || row > ROWS || number < 1 || number > SEATS) {
                return reject(user, "неверное место");
            }
            if (checked[row][number]) return reject(user, "дубликат места " + row + "/" + number);
            if (seats[row][number] != null) return reject(user, "отказ, занято " + row + "/" + number);
            checked[row][number] = true;
        }

        Booking booking = new Booking(user, places, limit);
        for (int[] place : booking.seats) {
            seats[place[0]][place[1]] = booking;
        }
        active.add(booking);
        reserved++;
        events.add(user + " · бронь " + booking.description() + " (" + booking.count + " шт.)");
        return booking;
    }

    private Booking reject(String user, String reason) {
        rejected++;
        events.add(user + " · " + reason);
        return null;
    }

    public synchronized boolean pay(Booking booking) {
        // оплатить можно только действующую бронь и только один раз
        if (!active.remove(booking)) return false;
        booking.paid = true;
        paid++;
        tickets += booking.count;
        events.add(booking.user + " · оплачено " + booking.count + " бил.");
        return true;
    }

    public synchronized void tick() {
        // при удалении идём с конца списка
        for (int i = active.size() - 1; i >= 0; i--) {
            Booking booking = active.get(i);
            booking.left--;
            if (booking.left == 0) {
                for (int[] place : booking.seats) {
                    seats[place[0]][place[1]] = null;
                }
                active.remove(i);
                expired++;
                events.add(booking.user + " · время истекло");
            }
        }
    }

    public Thread startClock() {
        Thread clock = new Thread(new Runnable() {
            public void run() {
                try {
                    while (true) {
                        Thread.sleep(1000);
                        tick();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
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

    public synchronized ArrayList<String> history() {
        return new ArrayList<String>(events);
    }
}
