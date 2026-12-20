import java.util.ArrayList;
import java.util.Random;

// одновременный запуск 20 покупателей
public class Race {
    private final Hall hall;
    private final int row, first, count;
    private final ArrayList<int[]> groups;
    private final int limit;
    private int ready;
    private boolean started;
    private Hall.Booking winner;

    private Race(Hall hall, int row, int first, int count, boolean randomMode, int limit) {
        this.hall = hall;
        this.row = row;
        this.first = first;
        this.count = count;
        groups = randomMode ? hall.freeGroups() : null;
        this.limit = limit;
    }

    private class Buyer implements Runnable {
        private final String name;

        Buyer(int number) {
            this.name = "Покупатель " + number;
        }

        public void run() {
            try {
                if (groups != null) {
                    buyRandom();
                } else {
                    awaitStart();
                    Hall.Booking booking = hall.reserve(name, row, first, count);
                    if (booking != null) winner = booking;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        // каждый покупатель выбирает от двух до четырёх соседствующих мест
        private void buyRandom() throws InterruptedException {
            Random random = new Random();
            int[] group = groups.get(random.nextInt(groups.size()));
            int row = group[0], first = group[1], count = group[2];
            boolean willPay = random.nextInt(4) != 0;

            // выбор сделан до старта и два потока могут выбрать одни места
            awaitStart();
            Hall.Booking booking = hall.reserve(name, row, first, count, limit);
            if (booking != null && willPay) {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                hall.pay(booking);
            }
            Thread.sleep(250);
        }
    }

    // покупатель сообщает о готовности и ждёт общего старта
    private synchronized void awaitStart() throws InterruptedException {
        ready++;
        notifyAll();
        while (!started) {
            wait();
        }
    }

    // запускаем всех после появления последнего покупателя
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

    public static boolean runRandom(Hall hall, int total, int limit) throws InterruptedException {
        Race race = new Race(hall, 0, 0, 0, true, limit);
        if (race.groups.isEmpty()) return false;
        race.startBuyers(total);
        return true;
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
