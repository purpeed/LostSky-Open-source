package dev.lostsky.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// Click GUI: a tab bar on top (Modules / Store / Cleanup, plus the HUD actions), one panel
// per category on the Modules tab, modules that expand into their settings. The Store tab is a
// config manager, the Cleanup tab holds its options and the self destruct button.
// Left click toggles a module, right click (or the + / - at the right) opens its settings.
public class Menu extends Screen {
    // palette
    // AMOLED palette: true black, silver hairlines, one silver accent.
    private static final int BG_TOP = 0xF7000000, BG_BOTTOM = 0xFB0A0A0C;
    private static final int PANEL = 0xF8080809, PANEL_RIM = 0x26FFFFFF;
    private static final int SETTINGS_BG = 0xFF050506;
    private static final int HOVER = 0x16FFFFFF;          // highlighted row
    private static final int ACCENT = 0xFFEDEDF0;         // checkbox / slider fill
    private static final int ACCENT_LIGHT = 0xFFFFFFFF;   // enabled module text
    private static final int TRACK = 0xFF1E1E22;          // slider track
    private static final int TRACK_HOVER = 0xFF2A2A2F;
    private static final int BOX_OFF = 0xFF121215, BOX_EDGE = 0xFF3A3A41;
    private static final int TEXT = 0xFFF1F1F3, TEXT_DIM = 0xFF8A8A92;
    private static final int LINE = 0x1AFFFFFF, LINE_STRONG = 0x30FFFFFF;

    private static final int GAP = 4, HEAD_H = 18, ROW_H = 13, MARGIN = 4;
    private static final int BAR_H = 18;

    // ---- model -------------------------------------------------------------------------------

    private interface Setting { String name(); }
    private record Check(String name, Supplier<Boolean> get, Runnable flip) implements Setting {}
    private record Slider(String name, IntSupplier get, IntConsumer set, int min, int max, int step,
                          IntFunction<String> fmt) implements Setting {}
    private record Range(String name, IntSupplier lo, IntSupplier hi, IntConsumer setLo, IntConsumer setHi,
                         int min, int max, int step) implements Setting {}
    private record Bind(String name, IntSupplier get, IntConsumer set) implements Setting {}
    private record Mode(String name, IntSupplier get, IntConsumer set, String... options) implements Setting {}

    private record Module(String name, Supplier<Boolean> on, Runnable toggle, List<Setting> settings) {}
    private record Category(String name, List<Module> modules) {}

    private static Module mod(String name, Supplier<Boolean> on, Runnable toggle, Setting... settings) {
        return new Module(name, on, toggle, List.of(settings));
    }

    private static IntFunction<String> plain() {
        return v -> Text.s("") + v;
    }

    private static IntFunction<String> unit(String u) {
        return v -> v + u;
    }

    private static Check check(String name, Supplier<Boolean> get, Runnable flip) {
        return new Check(name, get, flip);
    }

    private static Check tb(String name, Supplier<Boolean> get, Runnable flip) {
        return check(name, get, flip);
    }

    // Combat: everything that hits. Movement: lunge. Render: the whole HUD.
    // Client keeps the menu key; Cleanup has its own tab now.
    private static final List<Category> CATEGORIES = List.of(
            new Category(Text.s("Q29tYmF0"), List.of(
                    mod(Text.s("VHJpZ2dlciBCb3Q="), () -> Core.tbOn, () -> Core.tbOn = !Core.tbOn,
                            check(Text.s("UGxheWVycw=="), () -> Core.tbPlayers, () -> Core.tbPlayers = !Core.tbPlayers),
                            check(Text.s("TW9icw=="), () -> Core.tbMobs, () -> Core.tbMobs = !Core.tbMobs),
                            check(Text.s("QW5pbWFscw=="), () -> Core.tbAnimals, () -> Core.tbAnimals = !Core.tbAnimals),
                            check(Text.s("Q2xpY2sgQ3J5c3RhbA=="), () -> Core.tbOrb, () -> Core.tbOrb = !Core.tbOrb),
                            new Mode(Text.s("SGl0IG1vZGU="), () -> Core.hitMode, v -> Core.hitMode = v,
                                    Text.s("QWx3YXlz"), Text.s("T25seSBjcml0cw=="), Text.s("UHJpb3JpdGl6ZSBjcml0cw=="), Text.s("Q3JpdHMrc3ByaW50")),
                            new Slider(Text.s("UmVhY2g="), () -> Core.tbRange, v -> Core.tbRange = v, 20, 30, 1,
                                    v -> String.format(Text.s("JS4xZg=="), v / 10.0)),
                            new Slider(Text.s("TWlzcyBjaGFuY2U="), () -> Core.tbMiss, v -> Core.tbMiss = v, 0, 100, 5, v -> v + Text.s("LjAgJQ==")),
                            check(Text.s("V2hlbiBlYXRpbmc="), () -> Core.tbWhenEating, () -> Core.tbWhenEating = !Core.tbWhenEating),
                            check(Text.s("U2ltdWxhdGUgY2xpY2tz"), () -> Core.tbSimulate, () -> Core.tbSimulate = !Core.tbSimulate),
                            check(Text.s("U3dvcmQgb3IgYXhl"), () -> Core.tbAxe, () -> Core.tbAxe = !Core.tbAxe),
                            check(Text.s("U2tpcCBpbW11bmU="), () -> Core.skipImmune, () -> Core.skipImmune = !Core.skipImmune),
                            new Mode(Text.s("Q2xpY2sgbW9kZQ=="), () -> Core.clickMode, v -> Core.clickMode = v,
                                    Text.s("Q29vbGRvd24="), Text.s("Q1BT"), Text.s("RGVsYXk="), Text.s("U2VydmVyIGNvb2xkb3du")),
                            new Range(Text.s("Q29vbGRvd24="), () -> Core.tbCdMin, () -> Core.tbCdMax,
                                    v -> Core.tbCdMin = v, v -> Core.tbCdMax = v, 50, 100, 5),
                            new Slider(Text.s("Q1BT"), () -> Core.tbRate, v -> Core.tbRate = v, 1, 20, 1, plain()),
                            new Slider(Text.s("RGVsYXk="), () -> Core.tbDelay, v -> Core.tbDelay = v, 0, 10, 1, unit(Text.s("dA=="))),
                            check(Text.s("SHVtYW5pemU="), () -> Core.tbHuman, () -> Core.tbHuman = !Core.tbHuman),
                            new Slider(Text.s("UmVhY3Rpb24="), () -> Core.tbReact, v -> Core.tbReact = v, 0, 200, 10, unit(Text.s("bXM="))),
                            new Bind(Text.s("S2V5YmluZA=="), () -> Core.triggerKey, v -> Core.triggerKey = v)),
                    mod(Text.s("QXV0byBNYWNl"), () -> Core.autoMace, () -> Core.autoMace = !Core.autoMace,
                            check(Text.s("UGxheWVycw=="), () -> Core.macePlayers, () -> Core.macePlayers = !Core.macePlayers),
                            check(Text.s("TW9icw=="), () -> Core.maceMobs, () -> Core.maceMobs = !Core.maceMobs),
                            check(Text.s("QW5pbWFscw=="), () -> Core.maceAnimals, () -> Core.maceAnimals = !Core.maceAnimals)),
                    mod(Text.s("U2hpZWxkIEJyZWFr"), () -> Core.enabled, () -> Core.enabled = !Core.enabled,
                            check(Text.s("QXV0byBzd2Fw"), () -> Core.swapOn, () -> Core.swapOn = !Core.swapOn),
                            new Slider(Text.s("U2hpZWxkIHRpY2tz"), () -> Core.shieldTicks, v -> Core.shieldTicks = v, 0, 20, 1, unit(Text.s("dA=="))),
                            new Slider(Text.s("U3dhcCBkZWxheQ=="), () -> Core.swapDelay, v -> Core.swapDelay = v, 0, 500, 50, unit(Text.s("bXM="))),
                            check(Text.s("QXhlIHNwYW0="), () -> Core.axeSpam, () -> Core.axeSpam = !Core.axeSpam),
                            new Slider(Text.s("U3BhbSBkZWxheQ=="), () -> Core.spamDelay, v -> Core.spamDelay = v, 50, 1000, 50, unit(Text.s("bXM=")))),
                    mod(Text.s("U3R1biBTbGFt"), () -> Core.slamOn, () -> Core.slamOn = !Core.slamOn),
                    mod(Text.s("SGl0Ym94"), () -> Core.hitboxOn, () -> Core.hitboxOn = !Core.hitboxOn,
                            new Slider(Text.s("RXhwYW5k"), () -> Core.hitboxExpand, v -> Core.hitboxExpand = v, 0, 20, 1,
                                    v -> String.format(Text.s("JS4xZg=="), v / 10.0))),
                    mod(Text.s("UmVhY2g="), () -> Core.reachOn, () -> Core.reachOn = !Core.reachOn,
                            new Slider(Text.s("RGlzdGFuY2U="), () -> Core.reachDist, v -> Core.reachDist = v, 30, 60, 1,
                                    v -> String.format(Text.s("JS4xZg=="), v / 10.0))),
                    mod(Text.s("Q2xpY2sgQ3J5c3RhbA=="), () -> Core.orbOn, () -> Core.orbOn = !Core.orbOn,
                            new Slider(Text.s("UGxhY2UgZGVsYXk="), () -> Core.placeDelay, v -> Core.placeDelay = v, 0, 10, 1, unit(Text.s("dA=="))),
                            new Slider(Text.s("QnJlYWsgZGVsYXk="), () -> Core.breakDelay, v -> Core.breakDelay = v, 0, 10, 1, unit(Text.s("dA==")))))),
            new Category(Text.s("TW92ZW1lbnQ="), List.of(
                    mod(Text.s("THVuZ2U="), () -> Core.lungeEnabled, () -> Core.lungeEnabled = !Core.lungeEnabled,
                            new Bind(Text.s("S2V5YmluZA=="), () -> Core.lungeKey, v -> Core.lungeKey = v),
                            check(Text.s("U3BhbSAoaG9sZCBrZXkp"), () -> Core.lungeSpam, () -> Core.lungeSpam = !Core.lungeSpam),
                            new Slider(Text.s("V2FpdCBjb29sZG93bg=="), () -> Core.lungeCd, v -> Core.lungeCd = v, 0, 100, 5, unit(Text.s("JQ==")))),
                    mod(Text.s("UGVhcmwgQ2F0Y2g="), () -> Core.pearlOn, () -> Core.pearlOn = !Core.pearlOn,
                            new Bind(Text.s("S2V5YmluZA=="), () -> Core.pearlKey, v -> Core.pearlKey = v)))),
            new Category(Text.s("UmVuZGVy"), List.of(
                    mod(Text.s("V2F0ZXJtYXJr"), () -> Core.showSign, () -> Core.showSign = !Core.showSign),
                    mod(Text.s("RlBT"), () -> Core.showFps, () -> Core.showFps = !Core.showFps),
                    mod(Text.s("Q29vcmRz"), () -> Core.showCoords, () -> Core.showCoords = !Core.showCoords),
                    mod(Text.s("S2V5c3Ryb2tlcw=="), () -> Core.showKeys, () -> Core.showKeys = !Core.showKeys),
                    mod(Text.s("VGFyZ2V0SW5mbw=="), () -> Core.showTarget, () -> Core.showTarget = !Core.showTarget),
                    mod(Text.s("UGxheWVyTGlzdA=="), () -> Core.showPlayers, () -> Core.showPlayers = !Core.showPlayers),
                    mod(Text.s("TW9kdWxlTGlzdA=="), () -> Core.showModules, () -> Core.showModules = !Core.showModules),
                    mod(Text.s("R2hvc3QgSFVE"), () -> Core.ghost, () -> Core.ghost = !Core.ghost))),
            new Category(Text.s("Q2xpZW50"), List.of(
                    mod(Text.s("TWVudQ=="), () -> true, () -> Minecraft.getInstance().gui.setScreen(null),
                            new Bind(Text.s("S2V5YmluZA=="), () -> Core.menuKey, v -> Core.menuKey = v)))));

    // the Cleanup tab: the same settings the module used to show, plus the button
    private static final List<Setting> DESTRUCT_SETTINGS = List.of(
            new Bind(Text.s("S2V5YmluZA=="), () -> Core.destructKey, v -> Core.destructKey = v),
            new Mode(Text.s("TW9kZQ=="), () -> Core.destructMode, v -> Core.destructMode = v,
                    Text.s("RnVsbA=="), Text.s("TGlnaHQ=")),
            check(Text.s("UmVtb3ZlIGxvYWRlciA=") + Core.jarFileName(), () -> Core.sdRemoveJar,
                    () -> Core.sdRemoveJar = !Core.sdRemoveJar),
            check(Text.s("Q2xlYXIgcmVjZW50IC8gcmVjeWNsZQ=="), () -> Core.sdClearExplorer,
                    () -> Core.sdClearExplorer = !Core.sdClearExplorer),
            check(Text.s("U2F2ZSBjb25maWc="), () -> Core.sdSaveConfig,
                    () -> Core.sdSaveConfig = !Core.sdSaveConfig),
            check(Text.s("RnVsbCByZXNldCBjb25maWc="), () -> Core.sdResetConfig,
                    () -> Core.sdResetConfig = !Core.sdResetConfig));

    // click mode decides which of the timing settings are shown
    private static boolean visible(Module m, Setting s) {
        if (!m.name().equals(Text.s("VHJpZ2dlciBCb3Q="))) return true;
        String n = s.name();
        if (n.equals(Text.s("Q29vbGRvd24="))) return Core.clickMode == 0 || Core.clickMode == 3;
        if (n.equals(Text.s("Q1BT"))) return Core.clickMode == 1;
        if (n.equals(Text.s("RGVsYXk="))) return Core.clickMode == 2;
        if (n.equals(Text.s("UmVhY3Rpb24="))) return Core.tbHuman;
        return true;
    }

    // 0 Modules, 1 Store, 2 HUD (editor: move + reset), 3 Save, 4 Cleanup — one HUD button only
    private static final String[] BAR = {Text.s("TW9kdWxlcw=="), Text.s("U3RvcmU="), Text.s("SFVE"), Text.s("U2F2ZQ=="), Text.s("Q2xlYW51cA==")};
    private static final int PAGE_MODULES = 0, PAGE_CONFIG = 1, PAGE_DESTRUCT = 2;
    private static final Set<String> OPEN = new HashSet<>(); // modules whose settings are shown, kept between openings

    private int page = PAGE_MODULES;

    // ---- layout --------------------------------------------------------------------------------

    private record Panel(Category cat, int x1, int y1, int x2, int y2) {}
    // one clickable row: a module (set == null) or one of a module's settings
    private record Hit(Module mod, Setting set, int x1, int y1, int x2, int y2) {}
    // a config manager row: 0 load, 1 rename, 2 delete, 3 create, 4 import
    private record CfgHit(String name, int action, int x1, int y1, int x2, int y2) {}

    private final List<Panel> panels = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final List<CfgHit> cfgHits = new ArrayList<>();
    private Slider dragging;
    private Range dragRange;
    private boolean dragHi;
    private Bind binding;
    private int dragX1, dragX2;
    private long savedAt = -10_000;
    private long destructAt = -10_000; // first click arms it, a second click within 3s fires it
    static boolean justBoundMenuKey;    // keeps a freshly bound menu key from closing the menu

    // config manager panel
    private int cfgX1, cfgY1, cfgX2, cfgY2, cfgRows;
    private int cfgScroll;
    private String status = Text.s("");
    private long statusAt = -10_000;

    // self destruct tab panel
    private int sdX1, sdY1, sdX2, sdY2, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2;

    // name prompt (create / rename)
    private String promptTitle, promptText = Text.s("");
    private Consumer<String> promptDone;

    public Menu() {
        super(Component.literal(Text.s("TG9zdFNreQ==")));
    }

    // compact / responsive layout: shrink header, gaps and rows on small or narrow screens
    private boolean compact() {
        return height < 360 || width < 520;
    }

    private int barY() {
        return compact() ? 28 : 58;
    }

    private int panelTop() {
        return barY() + BAR_H + (compact() ? 10 : 14);
    }

    private int rowH() {
        return compact() ? 12 : ROW_H;
    }

    private int headH() {
        return compact() ? 16 : HEAD_H;
    }

    private void layout() {
        panels.clear();
        hits.clear();
        cfgHits.clear();
        switch (page) {
            case PAGE_CONFIG -> layoutConfig();
            case PAGE_DESTRUCT -> layoutDestruct();
            default -> layoutModules();
        }
    }

    private void layoutModules() {
        int n = CATEGORIES.size();
        int gap = compact() ? 3 : GAP;
        int colW = Math.max(88, Math.min(compact() ? 130 : 150, (width - 2 * MARGIN - (n - 1) * gap) / n));
        int startX = (width - (n * colW + (n - 1) * gap)) / 2;
        int rh = rowH();
        int hh = headH();
        for (int c = 0; c < n; c++) {
            Category cat = CATEGORIES.get(c);
            int x1 = startX + c * (colW + gap), x2 = x1 + colW;
            int y = panelTop() + hh;
            for (Module m : cat.modules()) {
                hits.add(new Hit(m, null, x1, y, x2, y + rh));
                y += rh;
                if (OPEN.contains(m.name())) {
                    for (Setting s : m.settings()) {
                        if (!visible(m, s)) continue;
                        hits.add(new Hit(m, s, x1, y, x2, y + rh));
                        y += rh;
                    }
                }
            }
            panels.add(new Panel(cat, x1, panelTop(), x2, y + 3));
        }
    }

    private void layoutConfig() {
        int w = Math.min(330, Math.max(200, width - 40));
        cfgX1 = (width - w) / 2;
        cfgX2 = cfgX1 + w;
        cfgY1 = panelTop();
        cfgRows = Math.max(3, Math.min(8, (height - cfgY1 - 150) / 26));
        cfgY2 = cfgY1 + 40 + cfgRows * 26 + 44;
        List<String> names = Store.names();
        cfgScroll = Math.max(0, Math.min(cfgScroll, Math.max(0, names.size() - cfgRows)));

        int top = cfgY1 + 34;
        int shown = Math.min(cfgRows, Math.max(0, names.size() - cfgScroll));
        for (int i = 0; i < shown; i++) {
            String name = names.get(cfgScroll + i);
            int y = top + i * 26;
            int x1 = cfgX1 + 10, x2 = cfgX2 - 10;
            cfgHits.add(new CfgHit(name, 0, x1, y, x2 - 66, y + 20));
            cfgHits.add(new CfgHit(name, 0, x2 - 62, y, x2 - 42, y + 20));
            cfgHits.add(new CfgHit(name, 1, x2 - 40, y, x2 - 20, y + 20));
            cfgHits.add(new CfgHit(name, 2, x2 - 18, y, x2, y + 20));
        }
        int bw = (w - 30) / 2, by = cfgY2 - 30;
        cfgHits.add(new CfgHit(Text.s(""), 3, cfgX1 + 10, by, cfgX1 + 10 + bw, by + 20));
        cfgHits.add(new CfgHit(Text.s(""), 4, cfgX2 - 10 - bw, by, cfgX2 - 10, by + 20));
    }

    private void layoutDestruct() {
        int w = Math.min(300, Math.max(200, width - 40));
        sdX1 = (width - w) / 2;
        sdX2 = sdX1 + w;
        sdY1 = panelTop();
        boolean small = compact();
        int x1 = sdX1 + 10, x2 = sdX2 - 10, y = sdY1 + 32, rowH = small ? 15 : 17, gap = small ? 4 : 5;
        for (Setting s : DESTRUCT_SETTINGS) {
            hits.add(new Hit(null, s, x1, y, x2, y + rowH));
            y += rowH + gap;
        }
        int bw = Math.min(190, w - 40);
        sdBtnX1 = (width - bw) / 2;
        sdBtnX2 = sdBtnX1 + bw;
        sdBtnY1 = y + 6;
        sdBtnY2 = sdBtnY1 + (small ? 20 : 22);
        sdY2 = sdBtnY2 + (small ? 28 : 36);
    }

    // top bar item rectangles: {x1, x2} for each entry of BAR
    private int[][] barSlots() {
        int total = 0;
        for (String s : BAR) total += Ui.width(font, s) + 18;
        int x = (width - total) / 2;
        int[][] r = new int[BAR.length][];
        for (int i = 0; i < BAR.length; i++) {
            int w = Ui.width(font, BAR[i]) + 18;
            r[i] = new int[]{x, x + w};
            x += w;
        }
        return r;
    }

    private int tabIndex() {
        return page == PAGE_CONFIG ? 1 : page == PAGE_DESTRUCT ? 4 : 0;
    }

    private String fit(String s, int maxW) {
        if (Ui.width(font, s) <= maxW) return s;
        while (s.length() > 1 && Ui.width(font, s + Text.s("Li4=")) > maxW) s = s.substring(0, s.length() - 1);
        return s + Text.s("Li4=");
    }

    private static boolean inside(int mx, int my, int x1, int y1, int x2, int y2) {
        return mx >= x1 && mx < x2 && my >= y1 && my < y2;
    }

    private void say(String text) {
        status = text;
        statusAt = System.currentTimeMillis();
    }

    // ---- drawing -------------------------------------------------------------------------------

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        layout();
        g.fillGradient(0, 0, width, height, BG_TOP, BG_BOTTOM);

        drawHeader(g);
        drawBar(g, mx, my);

        switch (page) {
            case PAGE_CONFIG -> drawConfig(g, mx, my);
            case PAGE_DESTRUCT -> drawDestruct(g, mx, my);
            default -> drawModules(g, mx, my);
        }

        if (promptTitle != null) drawPrompt(g);

        String mark = Text.s("TE9TVFNLWQ==") + Text.s("ICAtICBWMS4x");
        Ui.draw(g, font, mark, (width - Ui.width(font, mark)) / 2, height - 12, 0x59FFFFFF, false);
    }

    // ---- header ---------------------------------------------------------------------------------

    private int trackedWidth(String s, float scale, int gap) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            w += font.width(Character.toString(s.charAt(i)));
            if (i > 0) w += gap;
        }
        return Math.round(w * scale);
    }

    // uppercase wordmark with wide letter spacing, centered on the screen
    private void tracked(GuiGraphicsExtractor g, String s, int y, float scale, int gap, int color, boolean shadow) {
        int total = trackedWidth(s, scale, gap);
        float x = width / 2f / scale - total / (2f * scale);
        int yy = Math.round(y / scale);
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        for (int i = 0; i < s.length(); i++) {
            String ch = Character.toString(s.charAt(i));
            Ui.draw(g, font, ch, Math.round(x), yy, color, shadow);
            x += font.width(ch) + gap;
        }
        g.pose().popMatrix();
    }

    private void drawHeader(GuiGraphicsExtractor g) {
        boolean small = compact();
        tracked(g, Text.s("TE9TVFNLWQ=="), small ? 7 : 13, small ? 1f : 2f, small ? 3 : 6, ACCENT_LIGHT, true);
        if (!small) {
            String sub = Text.s("UFJFTUlVTSBDTElFTlQ=");
            int tw = trackedWidth(sub, 1f, 3);
            int cx = width / 2, sy = 47;
            Paint.hair(g, cx - tw / 2 - 50, cx - tw / 2 - 12, sy + 3, LINE);
            Paint.hair(g, cx + tw / 2 + 12, cx + tw / 2 + 50, sy + 3, LINE);
            tracked(g, sub, sy, 1f, 3, TEXT_DIM, false);
        }
        String build = Text.s("VjEuMQ==");
        Ui.draw(g, font, build, width - 8 - Ui.width(font, build), small ? 9 : 16, 0x66FFFFFF, false);
    }

    private void drawBar(GuiGraphicsExtractor g, int mx, int my) {
        int[][] slots = barSlots();
        int y = barY();
        Paint.shadow(g, slots[0][0], y, slots[BAR.length - 1][1], y + BAR_H, 2, 0, 1, 0x14);
        Paint.round(g, slots[0][0] - 1, y - 1, slots[BAR.length - 1][1] + 1, y + BAR_H + 1, PANEL_RIM);
        Paint.round(g, slots[0][0], y, slots[BAR.length - 1][1], y + BAR_H, PANEL);
        g.fill(slots[0][0] + 3, y + 1, slots[BAR.length - 1][1] - 3, y + 2, 0x12FFFFFF);
        for (int i = 0; i < BAR.length; i++) {
            boolean hover = inside(mx, my, slots[i][0], y, slots[i][1], y + BAR_H);
            boolean tab = i == 0 || i == 1 || i == 4;
            boolean on = tab && i == tabIndex();
            String label = i == 3 && System.currentTimeMillis() - savedAt < 1200 ? Text.s("U2F2ZWQh") : BAR[i];
            int color = on ? ACCENT_LIGHT : hover ? 0xFFFFFFFF : TEXT_DIM;
            int tx = slots[i][0] + (slots[i][1] - slots[i][0] - Ui.width(font, label)) / 2;
            if (hover && !on) g.fill(slots[i][0] + 2, y + 2, slots[i][1] - 2, y + BAR_H - 2, HOVER);
            if (i == 2 || i == 4) Paint.hair(g, slots[i][0], slots[i][0] + 1, y + 4, LINE);
            Ui.draw(g, font, label, tx, y + 5, color, false);
            if (on) {
                g.fill(slots[i][0] + 9, y + BAR_H - 3, slots[i][1] - 9, y + BAR_H - 2, ACCENT);
                g.fill(slots[i][0] + 13, y + BAR_H - 2, slots[i][1] - 13, y + BAR_H - 1, 0x24FFFFFF);
            }
        }
    }

    private void drawModules(GuiGraphicsExtractor g, int mx, int my) {
        for (Panel p : panels) {
            Paint.shadow(g, p.x1(), p.y1(), p.x2(), p.y2(), 3, 0, 2, 0x16);
            Paint.round(g, p.x1() - 1, p.y1() - 1, p.x2() + 1, p.y2() + 1, PANEL_RIM);
            Paint.roundGrad(g, p.x1(), p.y1(), p.x2(), p.y2(), 0xF80C0C0E, 0xF7050506);
            g.fill(p.x1() + 2, p.y1() + 1, p.x2() - 2, p.y1() + 2, 0x14FFFFFF);
            Ui.draw(g, font, p.cat().name(), p.x1() + 6, p.y1() + 5, 0xFFFFFFFF, true);
            int onCount = 0;
            for (Module mm : p.cat().modules()) if (mm.on().get()) onCount++;
            String count = onCount + Text.s("Lw==") + p.cat().modules().size();
            Ui.draw(g, font, count, p.x2() - 6 - Ui.width(font, count), p.y1() + 5, onCount > 0 ? TEXT : TEXT_DIM, false);
            Paint.hair(g, p.x1() + 4, p.x2() - 4, p.y1() + headH() - 3, LINE);
        }

        for (Hit h : hits) {
            boolean hover = inside(mx, my, h.x1(), h.y1(), h.x2(), h.y2());
            if (h.set() == null) drawModule(g, h, hover);
            else drawSetting(g, h, hover, mx);
        }
    }

    private void drawModule(GuiGraphicsExtractor g, Hit h, boolean hover) {
        Module m = h.mod();
        boolean on = m.on().get();
        boolean open = OPEN.contains(m.name());
        if (hover) g.fill(h.x1(), h.y1(), h.x2(), h.y2(), HOVER);
        if (on) {
            g.fill(h.x1(), h.y1() + 1, h.x1() + 2, h.y2() - 1, ACCENT);
            g.fill(h.x1() + 2, h.y1() + 1, h.x1() + 3, h.y2() - 1, 0x24FFFFFF);
        }
        int right = h.x2() - 6;
        int signW = 0;
        if (!m.settings().isEmpty()) {
            String sign = open ? Text.s("LQ==") : Text.s("Kw==");
            signW = Ui.width(font, sign) + 6;
            Ui.draw(g, font, sign, right - Ui.width(font, sign), h.y1() + 3, hover ? 0xFFFFFFFF : 0xFF55555D, false);
        }
        int color = on ? ACCENT_LIGHT : hover ? 0xFFFFFFFF : 0xFFB9B9C1;
        Ui.draw(g, font, fit(m.name(), h.x2() - h.x1() - 12 - signW), h.x1() + 6, h.y1() + 3, color, false);
    }

    private void drawSetting(GuiGraphicsExtractor g, Hit h, boolean hover, int mx) {
        g.fill(h.x1(), h.y1(), h.x2(), h.y2(), SETTINGS_BG);
        if (hover) g.fill(h.x1(), h.y1(), h.x2(), h.y2(), 0x07FFFFFF);
        int bx1 = h.x1() + 2, bx2 = h.x2() - 2, by1 = h.y1() + 1, by2 = h.y2() - 1;
        int ty = h.y1() + 3;
        Setting s = h.set();
        if (s instanceof Check c) {
            boolean on = c.get().get();
            int sx = h.x1() + 5, sy = h.y1() + 2;
            if (on) {
                g.fill(sx, sy, sx + 9, sy + 9, ACCENT);
                // black tick
                g.fill(sx + 1, sy + 4, sx + 3, sy + 6, 0xFF08080A);
                g.fill(sx + 2, sy + 5, sx + 4, sy + 7, 0xFF08080A);
                g.fill(sx + 3, sy + 6, sx + 5, sy + 8, 0xFF08080A);
                g.fill(sx + 4, sy + 4, sx + 6, sy + 7, 0xFF08080A);
                g.fill(sx + 5, sy + 3, sx + 7, sy + 6, 0xFF08080A);
                g.fill(sx + 6, sy + 2, sx + 8, sy + 4, 0xFF08080A);
            } else {
                g.fill(sx, sy, sx + 9, sy + 1, BOX_EDGE);
                g.fill(sx, sy + 8, sx + 9, sy + 9, BOX_EDGE);
                g.fill(sx, sy, sx + 1, sy + 9, BOX_EDGE);
                g.fill(sx + 8, sy, sx + 9, sy + 9, BOX_EDGE);
                g.fill(sx + 1, sy + 1, sx + 8, sy + 8, BOX_OFF);
            }
            Ui.draw(g, font, fit(c.name(), h.x2() - sx - 16), sx + 14, ty, hover ? 0xFFFFFFFF : TEXT, false);
        } else if (s instanceof Slider sl) {
            int v = sl.get().getAsInt();
            float t = (v - sl.min()) / (float) (sl.max() - sl.min());
            int fx = bx1 + Math.round(t * (bx2 - bx1));
            int ly = by2 - 2;
            g.fill(bx1, ly, bx2, by2, hover || dragging == sl ? 0xFF33333A : 0xFF26262B);
            if (fx > bx1) g.fill(bx1, ly, fx, by2, ACCENT);
            g.fill(Math.max(bx1, fx - 1), ly - 1, Math.min(bx2, fx + 1), by2, 0xFFFFFFFF);
            String val = sl.fmt().apply(v);
            int vw = Ui.width(font, val);
            Ui.draw(g, font, fit(sl.name(), bx2 - bx1 - vw - 14), bx1 + 4, ty, hover ? 0xFFFFFFFF : TEXT, false);
            Ui.draw(g, font, val, bx2 - 5 - vw, ty, hover ? 0xFFFFFFFF : 0xFFC9C9CF, false);
        } else if (s instanceof Range r) {
            float t1 = (r.lo().getAsInt() - r.min()) / (float) (r.max() - r.min());
            float t2 = (r.hi().getAsInt() - r.min()) / (float) (r.max() - r.min());
            int fx1 = bx1 + Math.round(t1 * (bx2 - bx1)), fx2 = bx1 + Math.round(t2 * (bx2 - bx1));
            int ly = by2 - 2;
            g.fill(bx1, ly, bx2, by2, hover || dragRange == r ? 0xFF33333A : 0xFF26262B);
            if (fx2 > fx1) {
                g.fill(fx1, ly, fx2, by2, ACCENT);
                g.fill(fx1, ly - 1, fx1 + 1, by2, 0xFFFFFFFF);
                g.fill(fx2 - 1, ly - 1, fx2, by2, 0xFFFFFFFF);
            }
            String val = r.lo().getAsInt() + Text.s("IC0g") + r.hi().getAsInt() + Text.s("JQ==");
            int vw = Ui.width(font, val);
            Ui.draw(g, font, fit(r.name(), bx2 - bx1 - vw - 14), bx1 + 4, ty, hover ? 0xFFFFFFFF : TEXT, false);
            Ui.draw(g, font, val, bx2 - 5 - vw, ty, hover ? 0xFFFFFFFF : 0xFFC9C9CF, false);
        } else if (s instanceof Bind b) {
            g.fill(bx1, by1, bx2, by2, 0xFF000000);
            g.fill(bx1, by1, bx2, by1 + 1, 0x66FFFFFF);
            g.fill(bx1, by2 - 1, bx2, by2, 0x66FFFFFF);
            int code = b.get().getAsInt();
            String label = binding == b ? Text.s("UFJFU1MgQSBLRVkuLi4=")
                    : Text.s("S0VZQklORCA=") + keyName(code);
            label = fit(label, bx2 - bx1 - 6);
            Ui.draw(g, font, label, bx1 + (bx2 - bx1 - Ui.width(font, label)) / 2, ty, 0xFFFFFFFF, false);
        } else if (s instanceof Mode md) {
            g.fill(bx1, by1, bx2, by2, hover ? TRACK_HOVER : TRACK);
            int i = Math.floorMod(md.get().getAsInt(), md.options().length);
            String val = md.options()[i];
            int vw = Ui.width(font, val);
            Ui.draw(g, font, fit(md.name(), bx2 - bx1 - vw - 18), bx1 + 4, ty, 0xFFFFFFFF, false);
            Ui.draw(g, font, val, bx2 - 10 - vw, ty, ACCENT_LIGHT, false);
            Ui.draw(g, font, Text.s("Pg=="), bx2 - 7, ty, 0xFF55555D, false);
        }
    }

    // ---- config manager ------------------------------------------------------------------------

    private void drawConfig(GuiGraphicsExtractor g, int mx, int my) {
        Paint.shadow(g, cfgX1, cfgY1, cfgX2, cfgY2, 4, 0, 2, 0x1C);
        Paint.round(g, cfgX1 - 1, cfgY1 - 1, cfgX2 + 1, cfgY2 + 1, PANEL_RIM);
        Paint.roundGrad(g, cfgX1, cfgY1, cfgX2, cfgY2, 0xF80C0C0E, 0xF7050506);
        g.fill(cfgX1 + 2, cfgY1 + 1, cfgX2 - 2, cfgY1 + 2, 0x14FFFFFF);
        String title = Text.s("U3RvcmUgTWFuYWdlcg==");
        Ui.draw(g, font, title, (width - Ui.width(font, title)) / 2, cfgY1 + 10, 0xFFFFFFFF, true);
        Paint.hair(g, cfgX1 + 10, cfgX2 - 10, cfgY1 + 26, LINE);

        List<String> names = Store.names();
        int top = cfgY1 + 34;
        if (names.isEmpty()) {
            String empty = Text.s("Tm8gc2F2ZWQgY29uZmlncw==");
            Ui.draw(g, font, empty, (width - Ui.width(font, empty)) / 2, top + 14, TEXT_DIM, false);
        }
        String active = Store.active();
        for (int i = 0; i < Math.min(cfgRows, Math.max(0, names.size() - cfgScroll)); i++) {
            String name = names.get(cfgScroll + i);
            int y = top + i * 26;
            int x1 = cfgX1 + 10, x2 = cfgX2 - 10;
            boolean hover = inside(mx, my, x1, y, x2, y + 20);
            boolean on = name.equals(active);
            Paint.round(g, x1, y, x2, y + 20, hover ? 0xFF141417 : SETTINGS_BG);
            if (on) {
                g.fill(x1, y + 2, x1 + 2, y + 18, ACCENT);
                Paint.hair(g, x1, x2, y, LINE_STRONG);
                Paint.hair(g, x1, x2, y + 19, LINE_STRONG);
            }
            Ui.draw(g, font, fit(name, x2 - x1 - 82), x1 + 8, y + 6, on ? ACCENT_LIGHT : TEXT, on);
            icon(g, 0, x2 - 58, y + 3, hover ? 0xFFFFFFFF : 0xFF77777F);
            icon(g, 1, x2 - 36, y + 3, hover ? 0xFFFFFFFF : 0xFF77777F);
            icon(g, 2, x2 - 14, y + 3, hover ? 0xFFFFFFFF : 0xFF77777F);
        }

        if (statusAt > 0 && System.currentTimeMillis() - statusAt < 2500) {
            Ui.draw(g, font, status, (width - Ui.width(font, status)) / 2, cfgY2 - 42, ACCENT_LIGHT, false);
        }

        int by = cfgY2 - 30;
        int bw = (cfgX2 - cfgX1 - 30) / 2;
        drawButton(g, Text.s("Q3JlYXRl"), cfgX1 + 10, by, cfgX1 + 10 + bw, by + 20, mx, my, true);
        drawButton(g, Text.s("SW1wb3J0"), cfgX2 - 10 - bw, by, cfgX2 - 10, by + 20, mx, my, false);

        if (names.size() > cfgRows) {
            int trackY1 = top, trackY2 = top + cfgRows * 26 - 4;
            g.fill(cfgX2 - 4, trackY1, cfgX2 - 2, trackY2, 0xFF1C1C20);
            int h = Math.max(10, (trackY2 - trackY1) * cfgRows / names.size());
            int y = trackY1 + (trackY2 - trackY1 - h) * cfgScroll / Math.max(1, names.size() - cfgRows);
            g.fill(cfgX2 - 4, y, cfgX2 - 2, y + h, 0xFF8A8A92);
        }
    }

    private void drawButton(GuiGraphicsExtractor g, String label, int x1, int y1, int x2, int y2, int mx, int my, boolean main) {
        boolean hover = inside(mx, my, x1, y1, x2, y2);
        if (main) {
            Paint.shadow(g, x1, y1, x2, y2, 2, 0, 1, 0x1C);
            Paint.round(g, x1, y1, x2, y2, hover ? 0xFFFFFFFF : ACCENT);
            Ui.draw(g, font, label, x1 + (x2 - x1 - Ui.width(font, label)) / 2, y1 + 6, 0xFF070709, true);
        } else {
            Paint.round(g, x1, y1, x2, y2, hover ? 0xFF1B1B1F : 0xFF0C0C0F);
            g.fill(x1 + 2, y1, x2 - 2, y1 + 1, hover ? 0x40FFFFFF : LINE_STRONG);
            Ui.draw(g, font, label, x1 + (x2 - x1 - Ui.width(font, label)) / 2, y1 + 6, 0xFFFFFFFF, false);
        }
    }

    // 0 load arrow, 1 pencil, 2 trash can; drawn in a 14x14 box at x, y
    private void icon(GuiGraphicsExtractor g, int kind, int x, int y, int c) {
        if (kind == 0) {
            g.fill(x + 1, y + 6, x + 9, y + 8, c);
            g.fill(x + 7, y + 3, x + 9, y + 6, c);
            g.fill(x + 7, y + 8, x + 9, y + 11, c);
        } else if (kind == 1) {
            for (int i = 0; i < 7; i++) g.fill(x + 2 + i, y + 9 - i, x + 5 + i, y + 12 - i, c);
            g.fill(x + 1, y + 10, x + 3, y + 12, c);
        } else {
            g.fill(x + 2, y + 3, x + 12, y + 4, c);
            g.fill(x + 5, y + 1, x + 9, y + 2, c);
            g.fill(x + 3, y + 4, x + 4, y + 12, c);
            g.fill(x + 10, y + 4, x + 11, y + 12, c);
            g.fill(x + 4, y + 11, x + 10, y + 12, c);
            g.fill(x + 6, y + 5, x + 7, y + 10, c);
            g.fill(x + 8, y + 5, x + 9, y + 10, c);
        }
    }

    // ---- self destruct tab ---------------------------------------------------------------------

    private void drawDestruct(GuiGraphicsExtractor g, int mx, int my) {
        Paint.shadow(g, sdX1, sdY1, sdX2, sdY2, 4, 0, 2, 0x18);
        Paint.round(g, sdX1 - 1, sdY1 - 1, sdX2 + 1, sdY2 + 1, PANEL_RIM);
        Paint.roundGrad(g, sdX1, sdY1, sdX2, sdY2, 0xF80C0C0E, 0xF7050506);
        g.fill(sdX1 + 2, sdY1 + 1, sdX2 - 2, sdY1 + 2, 0x14FFFFFF);
        String title = Text.s("Q2xlYW51cA==");
        Ui.draw(g, font, title, (width - Ui.width(font, title)) / 2, sdY1 + 10, 0xFFFFFFFF, true);
        Paint.hair(g, sdX1 + 10, sdX2 - 10, sdY1 + 26, LINE);

        for (Hit h : hits) drawSetting(g, h, inside(mx, my, h.x1(), h.y1(), h.x2(), h.y2()), mx);

        boolean hover = inside(mx, my, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2);
        String label = System.currentTimeMillis() - destructAt < 3000 ? Text.s("U3VyZT8=") : Text.s("Q2xlYW51cA==");
        Paint.shadow(g, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2, 2, 0, 1, 0x1C);
        Paint.round(g, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2, hover ? 0xFFFFFFFF : ACCENT);
        Ui.draw(g, font, label, (width - Ui.width(font, label)) / 2, sdBtnY1 + 6, 0xFF070709, true);

        boolean full = Core.destructMode == 0;
        String note = !full ? Text.s("TGlnaHQgbW9kZSBvbmx5IHN3aXRjaGVzIG1vZHVsZXMgb2ZmLg==")
                : Core.sdResetConfig ? Text.s("RnVsbDogamFyIHJlbW92ZWQsIGV2ZXJ5IHNhdmVkIGNvbmZpZyBkZWxldGVkLg==")
                : Core.sdSaveConfig ? Text.s("RnVsbDogamFyIHJlbW92ZWQsIHN3aXRjaGVkLW9mZiBzdGF0ZSBzYXZlZC4=")
                : Text.s("RnVsbDogamFyIHJlbW92ZWQsIHNhdmVkIGNvbmZpZyBsZWZ0IHVudG91Y2hlZC4=");
        String stop = Text.s("VHVybnMgb2ZmIGV2ZXJ5IG1vZHVsZSwgdGhlIEhVRCBhbmQgdGhlIG1lbnUga2V5Lg==");
        Ui.draw(g, font, stop, (width - Ui.width(font, stop)) / 2, sdY2 - 28, TEXT_DIM, false);
        Ui.draw(g, font, note, (width - Ui.width(font, note)) / 2, sdY2 - 16, TEXT_DIM, false);
    }

    // ---- name prompt ---------------------------------------------------------------------------

    private void startPrompt(String title, String initial, Consumer<String> done) {
        promptTitle = title;
        promptText = initial;
        promptDone = done;
    }

    private void finishPrompt() {
        String v = promptText.trim();
        Consumer<String> done = promptDone;
        promptTitle = null;
        promptText = Text.s("");
        promptDone = null;
        if (done != null && !v.isEmpty()) done.accept(v);
    }

    private void cancelPrompt() {
        promptTitle = null;
        promptText = Text.s("");
        promptDone = null;
    }

    private void drawPrompt(GuiGraphicsExtractor g) {
        g.fill(0, 0, width, height, 0x90000000);
        int w = 230, h = 58;
        int x1 = (width - w) / 2, y1 = (height - h) / 2, x2 = x1 + w, y2 = y1 + h;
        Paint.shadow(g, x1, y1, x2, y2, 5, 0, 2, 0x30);
        Paint.round(g, x1 - 1, y1 - 1, x2 + 1, y2 + 1, PANEL_RIM);
        Paint.roundGrad(g, x1, y1, x2, y2, 0xFA0C0C0E, 0xFA050506);
        g.fill(x1 + 2, y1 + 1, x2 - 2, y1 + 2, 0x14FFFFFF);
        Ui.draw(g, font, promptTitle, x1 + 10, y1 + 8, ACCENT_LIGHT, true);
        int bx1 = x1 + 10, bx2 = x2 - 10, by1 = y1 + 22, by2 = y1 + 38;
        g.fill(bx1, by1, bx2, by2, 0xFF000000);
        g.fill(bx1, by1, bx2, by1 + 1, 0x66FFFFFF);
        g.fill(bx1, by2 - 1, bx2, by2, 0x66FFFFFF);
        String caret = System.currentTimeMillis() / 500 % 2 == 0 ? Text.s("Xw==") : Text.s("IA==");
        String shown = promptText + caret;
        Ui.draw(g, font, fit(shown, bx2 - bx1 - 8), bx1 + 4, by1 + 4, 0xFFFFFFFF, false);
        String hint = Text.s("RW50ZXI6IHNhdmUgICBFc2M6IGNhbmNlbA==");
        Ui.draw(g, font, hint, x1 + 10, y2 - 12, TEXT_DIM, false);
    }

    // ---- input ---------------------------------------------------------------------------------

    // what a stored key code shows as: a key name or a mouse button name
    private static String keyName(int code) {
        if (code == GLFW.GLFW_KEY_UNKNOWN) return Text.s("Tk9ORQ==");
        var key = code <= -2
                ? InputConstants.Type.MOUSE.getOrCreate(-2 - code)
                : InputConstants.Type.KEYSYM.getOrCreate(code);
        return key.getDisplayName().getString().toUpperCase();
    }

    private void setSlider(Slider s, double mouseX, int x1, int x2) {
        double t = Math.max(0, Math.min(1, (mouseX - x1) / (double) (x2 - x1)));
        int steps = (s.max() - s.min()) / s.step();
        s.set().accept(s.min() + (int) Math.round(t * steps) * s.step());
    }

    private void setRange(Range r, double mouseX) {
        double t = Math.max(0, Math.min(1, (mouseX - dragX1) / (double) (dragX2 - dragX1)));
        int steps = (r.max() - r.min()) / r.step();
        int v = r.min() + (int) Math.round(t * steps) * r.step();
        if (dragHi) r.setHi().accept(Math.max(v, r.lo().getAsInt()));
        else r.setLo().accept(Math.min(v, r.hi().getAsInt()));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (promptTitle != null) {
            int code = event.key();
            if (code == GLFW.GLFW_KEY_ENTER || code == GLFW.GLFW_KEY_KP_ENTER) {
                finishPrompt();
            } else if (code == GLFW.GLFW_KEY_ESCAPE) {
                cancelPrompt();
            } else if (code == GLFW.GLFW_KEY_BACKSPACE) {
                if (!promptText.isEmpty()) {
                    promptText = promptText.substring(0, promptText.offsetByCodePoints(promptText.length(), -1));
                }
            }
            return true;
        }
        if (binding != null) {
            Bind b = binding;
            binding = null;
            int code = event.key();
            int key = code == GLFW.GLFW_KEY_ESCAPE || code == GLFW.GLFW_KEY_BACKSPACE
                    ? GLFW.GLFW_KEY_UNKNOWN : code;
            b.set().accept(key);
            justBoundMenuKey = key == Core.menuKey;
            Store.save();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (promptTitle != null) {
            int cp = event.codepoint();
            if ((Character.isLetterOrDigit(cp) || cp == ' ' || cp == '-' || cp == '_' || cp == '.')
                    && promptText.length() < Store.MAX_NAME) {
                promptText += new String(Character.toChars(cp));
            }
            return true;
        }
        return super.charTyped(event);
    }

    private boolean handleClick(MouseButtonEvent event) {
        layout();
        double mx = event.x(), my = event.y();
        int button = event.button();

        // the prompt swallows clicks, so nothing behind it changes by accident
        if (promptTitle != null) return true;

        // a click anywhere finishes a pending keybind, mouse buttons included
        if (binding != null && button >= 0) {
            Bind b = binding;
            binding = null;
            int code = Core.mouse(button);
            b.set().accept(code);
            justBoundMenuKey = code == Core.menuKey;
            Store.save();
            return true;
        }

        int[][] slots = barSlots();
        if (my >= barY() && my < barY() + BAR_H) {
            for (int i = 0; i < BAR.length; i++) {
                if (mx >= slots[i][0] && mx < slots[i][1] && button == 0) {
                    switch (i) {
                        case 0 -> page = PAGE_MODULES;
                        case 1 -> page = PAGE_CONFIG;
                        case 2 -> Minecraft.getInstance().gui.setScreen(new Editor());
                        case 3 -> {
                            Store.save();
                            savedAt = System.currentTimeMillis();
                        }
                        case 4 -> page = PAGE_DESTRUCT;
                    }
                    return true;
                }
            }
        }

        if (page == PAGE_CONFIG) return clickConfig(mx, my, button);
        if (page == PAGE_DESTRUCT && clickDestruct(mx, my, button)) return true;

        for (Hit h : hits) {
            if (mx < h.x1() || mx >= h.x2() || my < h.y1() || my >= h.y2()) continue;
            if (h.set() == null) {
                Module m = h.mod();
                boolean hasSettings = !m.settings().isEmpty();
                boolean onSign = mx >= h.x2() - 16;
                if (hasSettings && (button == 1 || (button == 0 && onSign))) {
                    if (!OPEN.remove(m.name())) OPEN.add(m.name());
                } else if (button == 0 || (button == 1 && !hasSettings)) {
                    m.toggle().run();
                    Store.save();
                }
            } else if (h.set() instanceof Check c) {
                if (button == 0) {
                    c.flip().run();
                    Store.save();
                }
            } else if (h.set() instanceof Slider sl) {
                if (button == 0) {
                    dragging = sl;
                    dragX1 = h.x1() + 2;
                    dragX2 = h.x2() - 2;
                    setSlider(sl, mx, dragX1, dragX2);
                }
            } else if (h.set() instanceof Range r) {
                if (button == 0) {
                    dragRange = r;
                    dragX1 = h.x1() + 2;
                    dragX2 = h.x2() - 2;
                    double t = (mx - dragX1) / (double) (dragX2 - dragX1);
                    double tl = (r.lo().getAsInt() - r.min()) / (double) (r.max() - r.min());
                    double th = (r.hi().getAsInt() - r.min()) / (double) (r.max() - r.min());
                    dragHi = Math.abs(t - th) < Math.abs(t - tl) || (Math.abs(t - th) == Math.abs(t - tl) && t > th);
                    setRange(r, mx);
                }
            } else if (h.set() instanceof Bind b) {
                if (button >= 0) binding = binding == b ? null : b;
            } else if (h.set() instanceof Mode md) {
                int len = md.options().length;
                md.set().accept(Math.floorMod(md.get().getAsInt() + (button == 1 ? -1 : 1), len));
                Store.save();
            }
            return true;
        }
        return false;
    }

    private boolean clickDestruct(double mx, double my, int button) {
        for (Hit h : hits) {
            if (!inside((int) mx, (int) my, h.x1(), h.y1(), h.x2(), h.y2())) continue;
            if (h.set() instanceof Bind b) {
                if (button >= 0) binding = binding == b ? null : b;
            } else if (h.set() instanceof Mode md) {
                int len = md.options().length;
                md.set().accept(Math.floorMod(md.get().getAsInt() + (button == 1 ? -1 : 1), len));
                Store.save();
            } else if (h.set() instanceof Check c) {
                if (button == 0) {
                    c.flip().run();
                    Store.save();
                }
            }
            return true;
        }
        if (inside((int) mx, (int) my, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2) && button == 0) {
            if (System.currentTimeMillis() - destructAt < 3000) Core.wipe();
            else destructAt = System.currentTimeMillis();
            return true;
        }
        return false;
    }

    private boolean clickConfig(double mx, double my, int button) {
        for (CfgHit h : cfgHits) {
            if (!inside((int) mx, (int) my, h.x1(), h.y1(), h.x2(), h.y2())) continue;
            switch (h.action()) {
                case 0 -> {
                    if (Store.select(h.name())) say(Text.s("TG9hZGVkIA==") + h.name());
                }
                case 1 -> startPrompt(Text.s("UmVuYW1lIGNvbmZpZw=="), h.name(), name -> {
                    if (Store.rename(h.name(), name)) say(Text.s("UmVuYW1lZCB0byA=") + name);
                    else say(Text.s("TmFtZSBhbHJlYWR5IHVzZWQ="));
                });
                case 2 -> {
                    if (Store.delete(h.name())) say(Text.s("RGVsZXRlZCA=") + h.name());
                }
                case 3 -> {
                    String name = Text.s("U3RvcmUg") + (Store.names().size() + 1);
                    startPrompt(Text.s("TmV3IGNvbmZpZw=="), name, n -> {
                        if (Store.create(n)) say(Text.s("Q3JlYXRlZCA=") + n);
                        else say(Text.s("TmFtZSBhbHJlYWR5IHVzZWQ="));
                    });
                }
                case 4 -> {
                    String cb = Minecraft.getInstance().keyboardHandler.getClipboard();
                    String name = Store.importFrom(cb);
                    say(name != null ? Text.s("SW1wb3J0ZWQg") + name : Text.s("Q2xpcGJvYXJkIGhhcyBubyBjb25maWc="));
                }
                default -> { }
            }
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (page == PAGE_CONFIG) {
            int before = cfgScroll;
            cfgScroll -= (int) Math.signum(scrollY);
            layoutConfig();
            if (cfgScroll != before) return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging != null) {
            setSlider(dragging, event.x(), dragX1, dragX2);
            return true;
        }
        if (dragRange != null) {
            setRange(dragRange, event.x());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        boolean handled = handleClick(event);
        if (dragging != null || dragRange != null) Store.save();
        dragging = null;
        dragRange = null;
        return handled || super.mouseReleased(event);
    }

    @Override
    public void removed() {
        Store.save();
        justBoundMenuKey = false;
        super.removed();
    }

    @Override
    public void onClose() {
        Store.save();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
