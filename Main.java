// консольный пример бронирования
public class Main {
    public static void main(String[] args) throws InterruptedException {
        Hall hall = new Hall();
        Thread clock = hall.startClock();

        // десять покупателей претендуют на одни и те же места
        Hall.Booking winner = Race.run(hall, 2, 4, 3, 10);
        for (String line : hall.history()) {
            System.out.println(line);
        }
        System.out.println("Успешных броней " + hall.reserved() + ", отказов " + hall.rejected());

        Thread.sleep(1000);
        if (hall.pay(winner)) {
            System.out.println(winner.user + " оплатил билеты");
        }

        // вторую бронь оставляем без оплаты
        Hall.Booking late = hall.reserve("Гость", 1, 1, 2);
        System.out.println("Оставляем два места без оплаты на 15 тактов.");
        while (hall.remaining(late) > 0) {
            Thread.sleep(100);
        }
        System.out.println("Отменено " + hall.expired() + ", продано билетов " + hall.tickets());

        clock.interrupt();
        clock.join();
    }
}
