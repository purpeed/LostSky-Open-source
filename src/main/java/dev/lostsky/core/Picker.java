package dev.lostsky.core;

import com.sun.tools.attach.VirtualMachineDescriptor;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.RoundRectangle2D;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicScrollBarUI;

// Injector window: AMOLED black, silver hairlines, a big LOSTSKY wordmark.
class Picker extends JFrame {
    private static final Color BG = new Color(0x000000);
    private static final Color PANEL = new Color(0x0A0A0C);
    private static final Color PANEL_HOVER = new Color(0x141417);
    private static final Color EDGE = new Color(0x26FFFFFF, true);
    private static final Color EDGE_STRONG = new Color(0x40FFFFFF, true);
    private static final Color HOVER = new Color(0x12FFFFFF, true);
    private static final Color TEXT = new Color(0xF2F2F3);
    private static final Color DIM = new Color(0x8A8A92);
    private static final Color FAINT = new Color(0x55555D);
    private static final Color ACCENT = new Color(0xEDEDF0);
    private static final Color OK = new Color(0xE6E6EA);
    private static final Color BAD = new Color(0xE8A0A0);

    private static final Font DISPLAY = poppins(48f);
    private static final Font HEAD = poppins(11f);
    private static final Font BODY = poppins(13f);
    private static final Font SMALL = poppins(11f);
    private static final Font TINY = poppins(9f);
    private static final Image ICON = loadIcon();

    private static Image loadIcon() {
        try (InputStream in = Picker.class.getResourceAsStream("/assets/lostsky/icon.png")) {
            return in == null ? null : ImageIO.read(in);
        } catch (Exception ignored) {
            return null;
        }
    }

    private final DefaultListModel<Game> model = new DefaultListModel<>();
    private final GameList list = new GameList(model);
    private final JLabel status = new JLabel();
    private final JLabel found = new JLabel();
    private final JButton attach = new FlatButton(Text.s("SW5qZWN0"), true);
    private final JButton refresh = new FlatButton(Text.s("UmVmcmVzaA=="), false);
    private List<VirtualMachineDescriptor> games = Collections.emptyList();
    private int hoverRow = -1;
    private Point dragAt, winAt;

    // moves the whole window, not the component the press landed on
    private final MouseAdapter drag = new MouseAdapter() {
        @Override
        public void mousePressed(MouseEvent e) {
            dragAt = e.getLocationOnScreen();
            winAt = Picker.this.getLocation();
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            if (dragAt == null) return;
            Point p = e.getLocationOnScreen();
            Picker.this.setLocation(winAt.x + p.x - dragAt.x, winAt.y + p.y - dragAt.y);
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            dragAt = null;
        }
    };

    private static final class Game {
        private final String pid, name;

        Game(String pid, String name) {
            this.pid = pid;
            this.name = name;
        }

        String pid() {
            return pid;
        }

        String name() {
            return name;
        }
    }

    Picker(String pid) {
        super(Text.s("TG9zdFNreQ=="));
        setUndecorated(true);
        setBackground(new Color(0, 0, 0, 0));
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setSize(620, 580);
        setMinimumSize(new Dimension(560, 530));
        setLocationRelativeTo(null);
        try (InputStream in = Picker.class.getResourceAsStream("/assets/lostsky/icon.png")) {
            if (in != null) setIconImage(ImageIO.read(in));
        } catch (Exception ignored) {
        }

        Surface root = new Surface();
        root.setLayout(new BorderLayout());
        root.setBorder(new EmptyBorder(0, 0, 0, 0));
        setContentPane(root);

        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(0, 30, 0, 30));
        root.add(body, BorderLayout.CENTER);

        body.add(new Header(), BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setOpaque(false);
        JPanel labels = new JPanel(new BorderLayout());
        labels.setOpaque(false);
        JLabel caption = new JLabel(Text.s("R0FNRSBQUk9DRVNTRVM="));
        caption.setFont(HEAD);
        caption.setForeground(DIM);
        found.setFont(TINY);
        found.setForeground(FAINT);
        labels.add(caption, BorderLayout.WEST);
        labels.add(found, BorderLayout.EAST);
        content.add(labels, BorderLayout.NORTH);

        list.setOpaque(false);
        list.setBackground(new Color(0, 0, 0, 0));
        list.setForeground(TEXT);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCursor(Cursor.getPredefinedCursor(Cursor.DEFAULT_CURSOR));
        list.setFixedCellHeight(46);
        list.setCellRenderer(new Row());
        list.setBorder(new EmptyBorder(0, 0, 0, 0));
        list.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                if (i >= 0 && !list.getCellBounds(i, i).contains(e.getPoint())) i = -1;
                if (i != hoverRow) {
                    hoverRow = i;
                    list.repaint();
                }
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseExited(MouseEvent e) {
                hoverRow = -1;
                list.repaint();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getClickCount() == 2) attachSelected();
            }
        });

        JScrollPane scroll = new JScrollPane(list);
        scroll.setOpaque(false);
        scroll.setBorder(BorderFactory.createLineBorder(EDGE));
        scroll.getViewport().setOpaque(false);
        scroll.getViewport().setBackground(BG);
        scroll.getVerticalScrollBar().setUI(new ThinScroll());
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.getHorizontalScrollBar().setPreferredSize(new Dimension(0, 0));
        content.add(scroll, BorderLayout.CENTER);

        status.setFont(SMALL);
        status.setForeground(DIM);
        status.setBorder(new EmptyBorder(4, 2, 2, 2));
        content.add(status, BorderLayout.SOUTH);
        body.add(content, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(16, 12));
        bottom.setOpaque(false);
        bottom.setBorder(new EmptyBorder(18, 0, 16, 0));

        JLabel hint = new JLabel(Text.s("U0VMRUNUIEEgUFJPQ0VTUywgVEhFTiBJTkpFQ1Q="));
        hint.setFont(TINY);
        hint.setForeground(FAINT);
        bottom.add(hint, BorderLayout.WEST);

        JPanel buttons = new JPanel(new GridLayout(1, 2, 10, 0));
        buttons.setOpaque(false);
        attach.setPreferredSize(new Dimension(150, 40));
        refresh.setPreferredSize(new Dimension(130, 40));
        buttons.add(refresh);
        buttons.add(attach);
        bottom.add(buttons, BorderLayout.EAST);
        body.add(bottom, BorderLayout.SOUTH);

        JPanel foot = new JPanel(new BorderLayout());
        foot.setOpaque(false);
        foot.setBorder(new EmptyBorder(0, 4, 18, 4));
        JLabel mark = new JLabel(Text.s("TE9TVFNLWQ==") + Text.s("ICAtICBWMS4x"));
        mark.setFont(TINY);
        mark.setForeground(FAINT);
        JLabel build = new JLabel(Text.s("VjEuMSAvIEZBQlJJQyAyNi4y"));
        build.setFont(TINY);
        build.setForeground(FAINT);
        foot.add(mark, BorderLayout.WEST);
        foot.add(build, BorderLayout.EAST);
        root.add(foot, BorderLayout.SOUTH);

        refresh.addActionListener(e -> refresh());
        attach.addActionListener(e -> attachSelected());
        attach.setEnabled(false);

        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"), "close");
        root.getActionMap().put("close", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dispose();
            }
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                roundWindow();
            }
        });
        installDrag(root);
        roundWindow();
        refresh();
        if (pid != null) {
            for (int i = 0; i < games.size(); i++) {
                if (games.get(i).id().equals(pid)) list.setSelectedIndex(i);
            }
            if (list.getSelectedIndex() >= 0) attachSelected();
        }
    }

    private void roundWindow() {
        try {
            setShape(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 22, 22));
        } catch (Exception ignored) {
        }
    }

    // every blank part of the window drags it; buttons, the list and scrollbar keep their own input
    private void installDrag(Component c) {
        if (!(c instanceof JButton) && !(c instanceof JList) && !(c instanceof JScrollBar)) {
            c.addMouseListener(drag);
            c.addMouseMotionListener(drag);
            c.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }
        if (c instanceof java.awt.Container) {
            for (Component child : ((java.awt.Container) c).getComponents()) installDrag(child);
        }
    }

    // ---- fonts ----------------------------------------------------------------------------------

    private static Font poppins(float size) {
        try (InputStream in = Picker.class.getResourceAsStream("/assets/lostsky/font/ui.ttf")) {
            if (in != null) return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(Font.PLAIN, size);
        } catch (Exception ignored) {
        }
        return new Font(Font.SANS_SERIF, Font.PLAIN, Math.round(size));
    }

    private static int trackedWidth(Graphics2D g, String s, Font f, int gap) {
        FontMetrics fm = g.getFontMetrics(f);
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            w += fm.charWidth(s.charAt(i));
            if (i > 0) w += gap;
        }
        return w;
    }

    private static void tracked(Graphics2D g, String s, int centerX, int baseline, Font f, int gap, Color c) {
        FontMetrics fm = g.getFontMetrics(f);
        int x = centerX - trackedWidth(g, s, f, gap) / 2;
        g.setFont(f);
        g.setColor(c);
        for (int i = 0; i < s.length(); i++) {
            String ch = Character.toString(s.charAt(i));
            g.drawString(ch, x, baseline);
            x += fm.stringWidth(ch) + gap;
        }
    }

    // ---- data -----------------------------------------------------------------------------------

    private void refresh() {
        games = Launcher.games();
        model.clear();
        for (VirtualMachineDescriptor d : games) model.addElement(new Game(d.id(), shortName(d.displayName())));
        status.setForeground(DIM);
        if (games.isEmpty()) {
            status.setText(Text.s("Tm8gcnVubmluZyBNaW5lY3JhZnQgZm91bmQuIFN0YXJ0IHRoZSBnYW1lLCB0aGVuIHByZXNzIFJlZnJlc2gu"));
            found.setText(Text.s("MCBGT1VORA=="));
            attach.setEnabled(false);
        } else {
            if (list.getSelectedIndex() < 0) list.setSelectedIndex(0);
            status.setText(games.size() == 1 ? Text.s("MSBnYW1lIHByb2Nlc3MgZm91bmQuIFNlbGVjdCBvbmUgYW5kIHByZXNzIEluamVjdC4=")
                    : Text.s("") + games.size() + Text.s("IGdhbWUgcHJvY2Vzc2VzIGZvdW5kLiBTZWxlY3Qgb25lIGFuZCBwcmVzcyBJbmplY3Qu"));
            found.setText(games.size() + Text.s("IEZPVU5E"));
            attach.setEnabled(true);
        }
        list.repaint();
    }

    private void attachSelected() {
        int i = list.getSelectedIndex();
        if (i < 0 || i >= games.size()) return;
        String pid = games.get(i).id();
        attach.setEnabled(false);
        status.setForeground(DIM);
        status.setText(Text.s("QXR0YWNoaW5nIHRvIHBpZCA=") + pid + Text.s("Li4u"));
        new Thread(() -> {
            String msg;
            boolean ok = true;
            try {
                msg = Launcher.attach(pid);
            } catch (Throwable t) {
                ok = false;
                msg = Text.s("SW5qZWN0aW9uIGZhaWxlZDog") + t.getMessage();
            }
            final String text = msg;
            final boolean good = ok;
            SwingUtilities.invokeLater(() -> {
                status.setForeground(good ? OK : BAD);
                status.setText(text);
                attach.setEnabled(true);
            });
        }, Text.s("bG9zdHNreS1hdHRhY2g=")).start();
    }

    private static String shortName(String display) {
        int dot = display.lastIndexOf('.');
        return dot >= 0 ? display.substring(dot + 1) : display;
    }

    // ---- surfaces -------------------------------------------------------------------------------

    private final class Surface extends JPanel {
        Surface() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(BG);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 22, 22);
            g2.setColor(EDGE_STRONG);
            g2.setStroke(new BasicStroke(1f));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 22, 22);
            g2.dispose();
        }
    }

    private final class Header extends JPanel {
        private final JButton close = new CloseButton();
        private Point dragAt, winAt;

        Header() {
            setOpaque(false);
            setLayout(null);
            setPreferredSize(new Dimension(10, 178));
            close.setBounds(0, 0, 30, 30);
            add(close);
            close.addActionListener(e -> dispose());
            addMouseListener(drag);
            addMouseMotionListener(drag);
            setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }

        @Override
        public void doLayout() {
            close.setBounds(getWidth() - 30, 18, 30, 30);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();

            // eyebrow
            g2.setFont(TINY);
            g2.setColor(FAINT);
            g2.drawString(Text.s("TUlORUNSQUZUIENMSUVOVA=="), 2, 23);

            // wordmark: silver gradient, wide tracking
            int baseline = 96;
            int tw = trackedWidth(g2, Text.s("TE9TVFNLWQ=="), DISPLAY, 13);
            int x = (w - tw) / 2;
            g2.setFont(DISPLAY);
            g2.setPaint(new GradientPaint(0, baseline - 40, new Color(0xFFFFFF),
                    0, baseline + 4, new Color(0x8E8E96)));
            FontMetrics fm = g2.getFontMetrics(DISPLAY);
            for (int i = 0; i < Text.s("TE9TVFNLWQ==").length(); i++) {
                String ch = Character.toString(Text.s("TE9TVFNLWQ==").charAt(i));
                g2.drawString(ch, x, baseline);
                x += fm.stringWidth(ch) + 13;
            }

            // subtitle with hairline rules
            String sub = Text.s("UFJFTUlVTSBDTElFTlQ=");
            g2.setFont(TINY);
            int sw = trackedWidth(g2, sub, HEAD, 4);
            tracked(g2, sub, w / 2, 122, HEAD, 4, DIM);
            g2.setColor(EDGE);
            g2.drawLine(w / 2 - sw / 2 - 56, 118, w / 2 - sw / 2 - 14, 118);
            g2.drawLine(w / 2 + sw / 2 + 14, 118, w / 2 + sw / 2 + 56, 118);

            // footer rule
            g2.setColor(EDGE);
            g2.drawLine(0, 158, w, 158);
            g2.dispose();
        }
    }

    // list that draws its own empty state
    private final class GameList extends JList<Game> {
        GameList(DefaultListModel<Game> m) {
            super(m);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getModel().getSize() != 0) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int cy = getHeight() / 2;
            if (ICON != null) {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.85f));
                g2.drawImage(ICON, getWidth() / 2 - 24, cy - 76, 48, 48, null);
                g2.setComposite(java.awt.AlphaComposite.SrcOver);
            }
            tracked(g2, Text.s("Tk8gR0FNRSBGT1VORA=="), getWidth() / 2, cy - 4, HEAD, 3, DIM);
            g2.dispose();
        }
    }

    private final class Row extends JPanel implements ListCellRenderer<Game> {
        private final JLabel pid = new JLabel();
        private final JLabel name = new JLabel();
        private boolean selected, hovered;

        Row() {
            setOpaque(false);
            setLayout(new BorderLayout(0, 2));
            setBorder(new EmptyBorder(7, 16, 7, 14));
            pid.setFont(TINY);
            pid.setForeground(FAINT);
            name.setFont(BODY);
            name.setForeground(TEXT);
            add(pid, BorderLayout.NORTH);
            add(name, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Game> l, Game g, int i,
                                                      boolean sel, boolean focus) {
            selected = sel;
            hovered = i == hoverRow;
            pid.setText(Text.s("UElEIA==") + g.pid());
            name.setText(g.name());
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            if (selected) {
                g2.setColor(PANEL_HOVER);
                g2.fillRoundRect(1, 2, w - 2, h - 5, 10, 10);
                g2.setColor(EDGE_STRONG);
                g2.drawRoundRect(1, 2, w - 3, h - 6, 10, 10);
                g2.setColor(ACCENT);
                g2.fillRoundRect(1, 11, 2, h - 22, 2, 2);
            } else if (hovered) {
                g2.setColor(HOVER);
                g2.fillRoundRect(1, 2, w - 2, h - 5, 10, 10);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class CloseButton extends JButton {
        private boolean hover;

        CloseButton() {
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (hover) {
                g2.setColor(HOVER);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 9, 9);
            }
            g2.setColor(hover ? Color.WHITE : FAINT);
            g2.setStroke(new BasicStroke(1.4f));
            int cx = getWidth() / 2, cy = getHeight() / 2, r = 5;
            g2.drawLine(cx - r, cy - r, cx + r, cy + r);
            g2.drawLine(cx + r, cy - r, cx - r, cy + r);
            g2.dispose();
        }
    }

    private static final class FlatButton extends JButton {
        private final boolean primary;
        private boolean hover;

        FlatButton(String label, boolean primary) {
            super(label);
            this.primary = primary;
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFont(HEAD);
            setForeground(primary ? new Color(0x070709) : Color.WHITE);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            boolean on = isEnabled();
            int w = getWidth(), h = getHeight();
            if (primary) {
                g2.setColor(!on ? new Color(0x2A2A30) : hover ? Color.WHITE : ACCENT);
                g2.fillRoundRect(0, 0, w, h, 10, 10);
                g2.setColor(!on ? FAINT : new Color(0x070709));
            } else {
                g2.setColor(hover && on ? new Color(0x1B1B1F) : new Color(0x0C0C0F));
                g2.fillRoundRect(0, 0, w, h, 10, 10);
                g2.setColor(hover && on ? EDGE_STRONG : EDGE);
                g2.drawRoundRect(0, 0, w - 1, h - 1, 10, 10);
                g2.setColor(on ? TEXT : FAINT);
            }
            String t = getText();
            FontMetrics fm = g2.getFontMetrics(HEAD);
            int tw = trackedWidth(g2, t, HEAD, 1);
            int x = (w - tw) / 2;
            int y = (h - fm.getHeight()) / 2 + fm.getAscent();
            g2.setFont(HEAD);
            for (int i = 0; i < t.length(); i++) {
                String ch = Character.toString(t.charAt(i));
                g2.drawString(ch, x, y);
                x += fm.stringWidth(ch) + 1;
            }
            g2.dispose();
        }
    }

    private static final class ThinScroll extends BasicScrollBarUI {
        @Override
        protected void configureScrollBarColors() {
            thumbColor = new Color(0x4A4A52);
            trackColor = BG;
        }

        @Override
        protected JButton createDecreaseButton(int orientation) {
            return zeroButton();
        }

        @Override
        protected JButton createIncreaseButton(int orientation) {
            return zeroButton();
        }

        private static JButton zeroButton() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            b.setMinimumSize(new Dimension(0, 0));
            b.setMaximumSize(new Dimension(0, 0));
            return b;
        }

        @Override
        protected void paintTrack(Graphics g, JComponent c, java.awt.Rectangle r) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(0x12FFFFFF, true));
            g2.fillRoundRect(r.x + 2, r.y, 4, r.height, 4, 4);
            g2.dispose();
        }

        @Override
        protected void paintThumb(Graphics g, JComponent c, java.awt.Rectangle r) {
            if (r.isEmpty() || !scrollbar.isEnabled()) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(isDragging ? new Color(0x8A8A92) : new Color(0x4A4A52));
            g2.fillRoundRect(r.x + 2, r.y, 4, r.height, 4, 4);
            g2.dispose();
        }
    }
}
