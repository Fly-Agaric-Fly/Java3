public class Tests {
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    private static void testBooking() {
        Hall hall = new Hall();
        check(hall.reserve("А", 0, 1, 1) == null, "Номер ряда");
        check(hall.reserve("А", 1, 10, 2) == null, "Конец ряда");
        check(hall.reserve("А", 1, 1, 0) == null, "Пустая бронь");
        Hall.Booking old = hall.reserve("Б", 1, 3, 3);
        check(hall.reserve("В", 1, 1, 3) == null && hall.at(1, 1) == null
                && hall.at(1, 2) == null, "Частичная бронь");
        for (int i = 1; i < Hall.LIMIT; i++) hall.tick();
        check(hall.remaining(old) == 1, "Ранняя отмена");
        hall.tick();
        for (int i = 3; i <= 5; i++) check(hall.at(1, i) == null, "Отмена группы");
        Hall.Booking next = hall.reserve("Г", 1, 3, 1);
        check(!hall.pay(old) && hall.pay(next) && !hall.pay(next), "Повторная оплата");
        for (int i = 0; i < Hall.LIMIT; i++) hall.tick();
        check(hall.reserve("Д", 1, 3, 1) == null && hall.isPaid(hall.at(1, 3)), "Повторная продажа");
        check(hall.reserved() == 2 && hall.rejected() == 5 && hall.expired() == 1
                && hall.tickets() == 1 && hall.paid() == 1 && hall.pending() == 0, "Статистика");
    }

    private static void testRejectedBooking() throws InterruptedException {
        Hall hall = new Hall();
        Hall.Booking other = hall.reserve("Другой", 1, 1, 1);
        Hall.Booking single = hall.reserve("Вы", 1, 1, 3);
        Hall.Booking group = Race.run(hall, 1, 1, 3, 10);
        check(single == null && group == null, "При отказе вернулась чужая бронь");
        check(hall.rejected() == 11 && hall.at(1, 1) == other, "Чужая бронь изменилась");
        check(hall.remaining(other) > 0 && hall.tickets() == 0, "Чужая бронь оплачена");
    }

    private static void testDoublePayment() throws InterruptedException {
        Hall single = new Hall();
        Hall.Booking winner = Race.run(single, 1, 1, 1, 10);
        check(single.reserved() == 1 && single.rejected() == 9, "Одно место");
        Thread first = new Thread(() -> single.pay(winner));
        Thread second = new Thread(() -> single.pay(winner));
        first.start();
        second.start();
        first.join();
        second.join();
        check(single.tickets() == 1 && single.paid() == 1, "Две одновременные оплаты");
    }

    private static void testOverlappingGroups() throws InterruptedException {
        Hall groups = new Hall();
        Thread firstBuyer = new Thread(() -> groups.reserve("А", 2, 1, 3));
        Thread secondBuyer = new Thread(() -> groups.reserve("Б", 2, 3, 3));
        firstBuyer.start();
        secondBuyer.start();
        firstBuyer.join();
        secondBuyer.join();
        Hall.Booking group = groups.at(2, 3);
        check(group != null && groups.reserved() == 1 && groups.rejected() == 1, "Пересечение");
        for (int s = 1; s <= 5; s++) {
            boolean inside = s >= group.first && s < group.first + group.count;
            check(groups.at(2, s) == (inside ? group : null), "Целостность группы");
        }
        check(groups.reserve("В", 3, 1, 10) != null, "Полный ряд");
        check(groups.pay(group), "Оплата группы");
        for (int j = 0; j < Hall.LIMIT; j++) groups.tick();
        check(groups.tickets() == 3 && groups.expired() == 1 && groups.pending() == 0,
                "Независимые брони");
    }

    private static void testPaymentAndTimeout() throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            Hall hall = new Hall();
            Hall.Booking b = Race.run(hall, 6, 8, 3, 10);
            check(hall.reserved() == 1 && hall.rejected() == 9
                    && b != null && b == hall.at(6, 8)
                    && b == hall.at(6, 9) && b == hall.at(6, 10), "Конкуренция");
            for (int j = 1; j < Hall.LIMIT; j++) hall.tick();
            Thread payment = new Thread(() -> hall.pay(b));
            Thread timeout = new Thread(() -> hall.tick());
            payment.start();
            timeout.start();
            payment.join();
            timeout.join();
            check(hall.paid() + hall.expired() == 1 && hall.pending() == 0
                    && hall.tickets() == 3 * hall.paid(), "Оплата и отмена");
            for (int s = 8; s <= 10; s++) {
                check(hall.at(6, s) == (hall.paid() == 1 ? b : null), "Места после гонки");
            }
        }
    }

    public static void main(String[] args) throws InterruptedException {
        testBooking();
        testRejectedBooking();
        testDoublePayment();
        testOverlappingGroups();
        testPaymentAndTimeout();
        System.out.println("все проверки пройдены, включая 100 запусков по 10 покупателей");
    }
}
