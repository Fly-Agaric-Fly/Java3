import java.awt.*;
import java.awt.geom.Arc2D;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import javax.swing.*;

// окно выбора мест и оплаты
public class Window extends JPanel {
    private static final int BUYERS = 20;
    private static final int BOOKING_TIME = 3;

    private static final Color BG = new Color(0x191919);
    private static final Color FREE = new Color(0x843940);
    private static final Color HOLD = new Color(0xffad83);
    private static final Color SOLD = new Color(0x393939);
    private static final Color SELECTED = Color.WHITE;
    private static final Font FONT = new Font("SansSerif", Font.PLAIN, 14);

    private final Hall hall;
    private final JButton[][] seats = new JButton[Hall.ROWS + 1][Hall.SEATS + 1];
    private final JButton reserve = button("Забронировать", FREE);
    private final JButton race = button("Запустить " + BUYERS + " покупателей", SOLD);
    private final JButton pay = button("Подтвердить оплату", FREE);
    private final JButton clear = button("Очистить зал", SOLD);
    private final JLabel selection = label("Выберите место");
    private final JLabel status = label("На оплату даётся " + Hall.LIMIT + " секунд");
    private final JLabel stats = label("");
    private final JTextArea log = new JTextArea();

    private final LinkedHashSet<String> selected = new LinkedHashSet<String>();
    private Hall.Booking current;
    private int shown;
    private volatile boolean running;

    private JLabel label(String title) {
        JLabel label = new JLabel(title, SwingConstants.CENTER);
        label.setFont(FONT);
        label.setForeground(Color.WHITE);
        return label;
    }

    private JButton button(String title, Color color) {
        JButton b = new JButton(title);
        b.setFont(FONT);
        b.setBackground(color);
        b.setForeground(Color.WHITE);
        b.setBorder(BorderFactory.createEmptyBorder(10, 4, 10, 4));
        b.setContentAreaFilled(false);
        b.setOpaque(true);
        return b;
    }

    Window(Hall hall) {
        this.hall = hall;
        setLayout(new BorderLayout(24, 0));
        setBackground(BG);
        setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        add(createHallPanel(), BorderLayout.CENTER);
        add(createInfoPanel(), BorderLayout.EAST);

        reserve.addActionListener(e -> book());
        race.addActionListener(e -> startRace());
        clear.addActionListener(e -> clearHall());
        pay.addActionListener(e -> {
            if (current != null) {
                hall.pay(current);
                current = null;
            }
            refresh();
        });
        refresh();
    }

    // первый столбец сетки занят номерами рядов
    private JPanel createHallPanel() {
        JPanel left = new JPanel(new BorderLayout(0, 16));
        left.setOpaque(false);
        left.add(createScreenPanel(), BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(Hall.ROWS, Hall.SEATS + 1, 6, 6));
        grid.setOpaque(false);
        for (int r = 1; r <= Hall.ROWS; r++) {
            grid.add(label("Ряд " + r));
            for (int s = 1; s <= Hall.SEATS; s++) {
                int line = r, place = s;
                seats[r][s] = button("" + s, FREE);
                seats[r][s].addActionListener(e -> choose(line, place));
                grid.add(seats[r][s]);
            }
        }
        left.add(grid, BorderLayout.CENTER);

        JPanel controls = new JPanel(new GridLayout(4, 1, 0, 6));
        controls.setOpaque(false);
        controls.add(label("Кликните по любому свободному месту (до 10, можно с разных рядов)"));
        controls.add(reserve);
        controls.add(race);
        controls.add(clear);
        left.add(controls, BorderLayout.SOUTH);
        return left;
    }

    private JPanel createScreenPanel() {
        JPanel screen = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                int leftMargin = 70, rightMargin = 10;
                int arcW = w - leftMargin - rightMargin, arcH = h * 2;

                Arc2D arc = new Arc2D.Double(leftMargin, 0, arcW, arcH, 0, 180, Arc2D.OPEN);
                g2.setColor(new Color(0x2a2a2a));
                g2.fill(arc);
                g2.setColor(new Color(0x666666));
                g2.setStroke(new BasicStroke(2f));
                g2.draw(arc);

                g2.setColor(Color.WHITE);
                g2.setFont(new Font("SansSerif", Font.BOLD, 13));
                FontMetrics fm = g2.getFontMetrics();
                String text = "Э К Р А Н";
                g2.drawString(text, leftMargin + (arcW - fm.stringWidth(text)) / 2, h - 6);
                g2.dispose();
            }
        };
        screen.setOpaque(false);
        screen.setPreferredSize(new Dimension(600, 44));
        return screen;
    }

    private JPanel createInfoPanel() {
        JPanel right = new JPanel(new BorderLayout(0, 8));
        right.setOpaque(false);
        right.setPreferredSize(new Dimension(304, 480));
        JPanel info = new JPanel(new GridLayout(5, 1, 0, 4));
        info.setOpaque(false);
        info.add(selection);
        info.add(status);
        info.add(pay);
        info.add(stats);
        info.add(label("Журнал потоков"));
        right.add(info, BorderLayout.NORTH);

        log.setFont(FONT);
        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        log.setBackground(SOLD);
        log.setForeground(Color.WHITE);
        log.setMargin(new Insets(8, 8, 8, 8));
        right.add(new JScrollPane(log));
        return right;
    }

    private void clearHall() {
        if (running) return;
        hall.clear();
        current = null;
        selected.clear();
        shown = 0;
        log.setText("");
        selection.setText("Выберите место");
        status.setText("На оплату даётся " + Hall.LIMIT + " секунд");
        refresh();
    }

    // повторное нажатие снимает выделение
    private void choose(int row, int seat) {
        if (running) return;
        Hall.Booking booking = hall.at(row, seat);
        if (booking != null) {
            current = booking;
            refresh();
            return;
        }

        String key = row + "," + seat;
        if (selected.contains(key)) {
            selected.remove(key);
        } else {
            if (selected.size() >= Hall.MAX_PER_PURCHASE) {
                JOptionPane.showMessageDialog(this,
                        "Максимум " + Hall.MAX_PER_PURCHASE + " мест за одну покупку");
                return;
            }
            selected.add(key);
        }
        refresh();
    }

    private void book() {
        if (selected.isEmpty()) return;
        List<int[]> places = new ArrayList<int[]>();
        for (String key : selected) {
            String[] parts = key.split(",");
            int row = Integer.parseInt(parts[0]);
            int seat = Integer.parseInt(parts[1]);
            places.add(new int[]{row, seat});
        }

        running = true;
        refresh();

        Thread worker = new Thread(() -> {
            Hall.Booking result = hall.reserveSeats("Вы", places);
            SwingUtilities.invokeLater(() -> {
                current = result;
                selected.clear();
                running = false;
                if (result == null) {
                    selection.setText("Не удалось забронировать места");
                    status.setText("Выберите свободные места");
                }
                refresh();
            });
        });
        worker.start();
    }

    // ждём покупателей в отдельном потоке чтобы окно не зависало
    private void startRace() {
        running = true;
        current = null;
        selected.clear();
        selection.setText("Покупатели выбирают места");
        status.setText("Запущено потоков: " + BUYERS);
        refresh();

        Thread worker = new Thread(() -> {
            try {
                boolean started = Race.runRandom(hall, BUYERS, BOOKING_TIME);
                SwingUtilities.invokeLater(() -> {
                    running = false;
                    if (started) {
                        selection.setText("Гонка завершена");
                        status.setText("Все " + BUYERS + " потоков отработали");
                    } else {
                        selection.setText("Нет двух свободных мест подряд");
                        status.setText("Можно выбрать места вручную");
                    }
                    refresh();
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                SwingUtilities.invokeLater(() -> {
                    running = false;
                    selection.setText("Запуск прерван");
                    status.setText("Попробуйте ещё раз");
                    refresh();
                });
            }
        });
        worker.start();
    }

    private void updateSeats() {
        for (int r = 1; r <= Hall.ROWS; r++) {
            for (int s = 1; s <= Hall.SEATS; s++) {
                Hall.Booking b = hall.at(r, s);
                Color color = FREE;
                if (b != null) color = hall.isPaid(b) ? SOLD : HOLD;
                else if (selected.contains(r + "," + s)) color = SELECTED;

                seats[r][s].setBackground(color);
                seats[r][s].setForeground(color == FREE || color == SOLD ? Color.WHITE : BG);
                seats[r][s].setText(color == SOLD ? "×" : "" + s);
            }
        }
    }

    void refresh() {
        updateSeats();
        int left = hall.remaining(current);
        reserve.setEnabled(!selected.isEmpty() && !running);
        race.setEnabled(!running);
        clear.setEnabled(!running);
        pay.setEnabled(left > 0);

        if (current != null) {
            selection.setText(current.description());
            String state = hall.isPaid(current) ? "Оплачено" : "Бронь истекла";
            if (left > 0) state = "До оплаты " + left + " с";
            status.setText(current.user + " · " + state);
        } else if (!selected.isEmpty()) {
            selection.setText("Выбрано мест: " + selected.size());
            status.setText(running ? "Бронирование…" : "На оплату даётся " + Hall.LIMIT + " секунд");
        }

        stats.setText("<html>Брони " + hall.reserved() + " · Отказы " + hall.rejected()
                + "<br>Истекли " + hall.expired() + " · Продано билетов " + hall.tickets() + "</html>");

        updateLog();
    }

    // дописываем только новые события
    private void updateLog() {
        ArrayList<String> events = hall.history();
        if (shown < events.size()) {
            while (shown < events.size()) {
                log.append(events.get(shown) + "\n");
                shown++;
            }
            log.setCaretPosition(log.getDocument().getLength());
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                showWindow();
            }
        });
    }

    private static void showWindow() {
        Hall hall = new Hall();
        Window window = new Window(hall);
        JFrame frame = new JFrame("Кинозал");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.add(window);
        frame.setMinimumSize(new Dimension(920, 560));
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        hall.startClock();
        new Timer(250, e -> window.refresh()).start();
    }
}
