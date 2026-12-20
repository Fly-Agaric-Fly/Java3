import java.util.Random;

public class Race {
    private final Hall hall;
    private final int row, first, count;
    private final boolean randomMode;
    private final int limit;
    private int ready;
    private boolean started;
    private Hall.Booking winner;

    private Race(Hall hall, int row, int first, int count, boolean randomMode, int limit) {
        this.hall = hall;
        this.row = row;
        this.first = first;
        this.count = count;
        this.randomMode = randomMode;
        this.limit = limit;
    }

    private class Buyer implements Runnable {
        private final String name;
        private final int number;

        Buyer(int number) {
            this.number = number;
            this.name = "Покупатель " + number;
        }

        public void run() {
            try {
                awaitStart();
                if (randomMode) {
                    Random r = new Random();
                    int rRow = 1 + r.nextInt(Hall.ROWS);
                    int rCount = 2 + r.nextInt(3); // 2..4 места
                    int rFirst = 1 + r.nextInt(Hall.SEATS - rCount + 1);
                    boolean willPay = r.nextInt(4) != 0; // 75% покупают

                    Hall.Booking booking = hall.reserve(name, rRow, rFirst, rCount, limit);
                    if (booking != null) {
                        if (winner == null) winner = booking;
                        if (willPay) {
                            try { Thread.sleep(300); } catch (InterruptedException ignored) {}
                            hall.pay(booking);
                        }
                    }
                    Thread.sleep(250); // для наглядности в GUI
                } else {
                    Hall.Booking booking = hall.reserve(name, row, first, count);
                    if (booking != null) {
                        winner = booking;
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private synchronized void awaitStart() throws InterruptedException {
        ready++;
        notifyAll();
        while (!started) {
            wait();
        }
    }

    private synchronized void startAll(int total) throws InterruptedException {
        while (ready < total) {
            wait();
        }
        started = true;
        notifyAll();
    }

    public static Hall.Booking run(Hall hall, int row, int first, int count, int total)
            throws InterruptedException {
        Race race = new Race(hall, row, first, count, false, Hall.LIMIT);
        race.startBuyers(total);
        return race.winner;
    }

    public static void runRandom(Hall hall, int total, int limit) throws InterruptedException {
        Race race = new Race(hall, 0, 0, 0, true, limit);
        race.startBuyers(total);
    }

    private void startBuyers(int total) throws InterruptedException {
        Thread[] buyers = new Thread[total];
        for (int i = 0; i < total; i++) {
            Buyer buyer = new Buyer(i + 1);
            buyers[i] = new Thread(buyer, buyer.name);
            buyers[i].start();
        }
        try {
            startAll(total);
            for (Thread buyer : buyers) {
                buyer.join();
            }
        } catch (InterruptedException e) {
            for (Thread buyer : buyers) {
                buyer.interrupt();
            }
            throw e;
        }
    }
}