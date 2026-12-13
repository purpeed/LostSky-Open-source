package dev.lostsky.core;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class Core implements ClientModInitializer {
    public static boolean enabled = true;
    public static int delayTicks = 0;
    public static boolean swapOn = true;

    public static boolean tbOn = false;
    // triggerbot targets
    public static boolean tbPlayers = true;
    public static boolean tbMobs = false;
    public static boolean tbAnimals = false;
    public static boolean tbOrb = false;
    // triggerbot behaviour
    public static int hitMode = 0;            // 0 Always, 1 Only crits, 2 Prioritize crits, 3 Crits+sprint
    public static int tbRange = 30;           // tenths of a block; the game itself caps this at 3.0
    public static int tbMiss = 0;             // percent chance to skip a click
    public static boolean tbHuman = true;     // ghost timing: reaction delay before the first hit + jittered CPS
    public static int tbReact = 60;           // longest reaction delay in ms
    public static boolean tbWhenEating = false;
    public static boolean tbSimulate = true;  // true: real key press, false: direct attack
    public static boolean tbAxe = false;      // also trigger while holding an axe
    public static int clickMode = 0;          // 0 Cooldown, 1 CPS, 2 Delay, 3 Server cooldown
    public static int tbCdMin = 90;           // cooldown to wait for is picked between min and max (percent)
    public static int tbCdMax = 100;
    public static int tbRate = 10;
    public static int tbDelay = 0;            // ticks, in delay mode
    // keys, stored as GLFW codes and read straight from the window (independent of Minecraft's
    // key bindings, so they also work when the jar was injected instead of loaded as a mod)
    public static int menuKey = GLFW.GLFW_KEY_RIGHT_SHIFT;
    private long tbLastClick = 0;
    private float tbCdRoll = 1.0F;
    private Entity tbSeen;                 // target the reaction delay is measured for
    private long tbSeenAt, tbReactAt, tbNextClick;

    // shield breaker
    public static int shieldTicks = 0;        // ticks the shield must have been up before breaking it
    public static int swapDelay = 0;          // ms to wait after swapping to the axe
    public static boolean axeSpam = false;    // keep swinging the axe while the shield is up
    public static int spamDelay = 100;        // ms between axe swings in spam mode
    private int blockTicks = 0;
    private long swapAt = 0;
    private long nextAxeAt = 0;

    private int swordWaited = 0;
    private int offTarget = 0;
    private Player lastTarget = null;
    public static boolean slamOn = true;

    public static boolean autoMace = true;
    public static boolean maceMobs = false, maceAnimals = false;   // extra AutoMace targets, players and armor stands are the base
    public static boolean macePlayers = true;
    public static boolean skipImmune = true;   // never swing at players that can't take damage right now

    // Hitbox expander: grows entity AABBs used by the mod's combat raycast
    public static boolean hitboxOn = false;
    public static int hitboxExpand = 5;        // tenths of a block (0.5 default)

    // Reach extender: allows the mod's combat assists to target farther than vanilla 3.0
    public static boolean reachOn = false;
    public static int reachDist = 35;          // tenths of a block (3.5 default)
    static boolean destructed = false;         // set by Cleanup: everything stays off until the game restarts
    private static boolean initialized = false; // onInitializeClient already ran (guards a repeated attach)
    // spear lunge: hold the key to spam it, each jab waits for the held item's cooldown first
    public static boolean lungeEnabled = true;
    public static boolean lungeSpam = true;
    public static int lungeCd = 100;          // percent of the held item's attack cooldown to wait for

    // Pearl Catch: while on, throw an ender pearl (any angle); auto wind-charge intercepts it (Macecore-style).
    public static boolean pearlOn = false;

    public static boolean orbOn = false;
    public static int placeDelay = 2;
    public static int breakDelay = 2;

    private int orbWait = 0;
    // registry ids compared as text: keeps the entity/item class names out of the jar
    private static final Identifier ORB_ID = Identifier.fromNamespaceAndPath(Text.s("bWluZWNyYWZ0"), Text.s("ZW5kX2NyeXN0YWw="));
    public static boolean showFps = true;
    public static boolean showCoords = true;
    public static boolean showKeys = true;
    public static boolean showSign = true;
    static long lungeClickAt; // when the lunge last clicked, for the keystroke display
    public static boolean showModules = true;
    public static boolean showTarget = true;   // health + armor of the player you aim at (or the closest one)
    public static boolean showPlayers = false; // health + armor of the nearby players
    public static boolean ghost = true;        // hide the whole HUD: nothing on screen unless a module is opened
    public static int lungeKey = GLFW.GLFW_KEY_N;
    public static int pearlKey = GLFW.GLFW_KEY_Z;
    public static int triggerKey = GLFW.GLFW_KEY_UNKNOWN; // -1 = no key
    public static int destructKey = GLFW.GLFW_KEY_UNKNOWN;

    // self destruct options, changed in the Cleanup tab
    public static int destructMode = 0;        // 0 Full (wipe files too), 1 Light (only switch everything off)
    public static boolean sdRemoveJar = true;  // delete the loaded jar from the mods folder
    public static boolean sdResetConfig = true;
    public static boolean sdSaveConfig = true; // write the switched-off state to the active config
    public static boolean sdClearExplorer = true;  // Windows: clear recent files / jump lists / recycle traces
    // HUD positions, changed with the Move HUD screen. The module list x is its right edge.
    public static int hudWatermarkX = 4, hudWatermarkY = 4;
    public static int hudCoordsX = 4, hudCoordsY = 24;
    public static int hudKeysX = 4, hudKeysY = 43;
    public static int hudModulesX = 100000, hudModulesY = 4;
    public static int hudTargetX = 4, hudTargetY = 125;
    public static int hudPlayersX = 4, hudPlayersY = 170;

    private int maceLockout = 0;
    private int lungeTicks = 0;   // > 0 while a lunge is running
    private int lungeReturn = -1;
    private int returnSlot = -1;
    // Wind-charge pearl catch state (Macecore-style)
    private int pearlStage = 0;          // 0 idle, 1 waiting to throw charge, 2 thrown / restore
    private int pearlTimer = 0;
    private int pearlReturnSlot = -1;
    private float pearlReturnPitch = 0f;
    private float pearlThrowYaw = 0f;
    private int pearlOwnerId = -1;       // entity id of the pearl we are catching

    private int waited = 0;
    private int lockout = 0;

    // stun slam runs over two ticks: the axe click goes out first, the mace click follows on the next tick
    private int slamStage = 0;
    private Player slamTarget = null;
    private static final float SLAM_MIN_FALL = 2.0F;   // mace needs > 1.5, keep a margin for the extra tick
    private static final int AXE_LOCKOUT = 2;          // ticks to wait for the server to drop the shield
    private static final int SLAM_LOCKOUT = 5;
    private static final int SLAM_WINDOW = 3;         // extra ticks allowed for the aim to come back
    private static final double HIT_DIST = 3.0, HIT_MARGIN = 0.35;

    // Triggerbot ignores safezone / lobby (adventure, spawn invulnerability, hub flags).
    // Damage-immunity frames are still skipped when Skip immune is on.
    private static boolean triggerBlocked(Entity e) {
        if (!skipImmune) return false;
        return e instanceof LivingEntity && e.invulnerableTime > 10;
    }

    // Lobby players (creative, spectator, invulnerable, instabuild, lobby flight) are never swung at.
    // skipImmune also skips the short damage-immunity window after a real hit.
    private static boolean immune(Entity e) {
        if (lobby(e)) return true;
        if (!skipImmune) return false;
        return e instanceof LivingEntity && e.invulnerableTime > 10;
    }

    private static boolean lobby(Entity e) {
        if (!(e instanceof Player p)) return false;

        // 1) Tab-list game mode (reliable for remote players; entity flags often stay SURVIVAL in hubs)
        if (nonSurvivalMode(p.getUUID())) return true;

        // 2) Entity-side flags (work when the server actually syncs them)
        if (p.isCreative() || p.isSpectator() || p.isInvulnerable()) return true;
        try {
            if (!p.isAttackable()) return true;
        } catch (Throwable ignored) {
        }
        var a = p.getAbilities();
        if (a.invulnerable || a.instabuild) return true;
        // lobby hubs often leave people flying without an elytra
        if (a.mayfly && a.flying && !p.isFallFlying()) return true;

        // 3) If we ourselves are in a lobby/hub state, never swing at other players
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player != p && selfInLobby(mc)) return true;

        return false;
    }

    /** True when the tab-list reports this UUID as creative / spectator / adventure (non-survival). */
    private static boolean nonSurvivalMode(java.util.UUID uuid) {
        try {
            var conn = Minecraft.getInstance().getConnection();
            if (conn == null) return false;
            var info = conn.getPlayerInfo(uuid);
            if (info == null) return false;
            GameType mode = info.getGameMode();
            if (mode == null) return false;
            // hubs commonly use CREATIVE, SPECTATOR, or ADVENTURE
            return mode == GameType.CREATIVE || mode == GameType.SPECTATOR || mode == GameType.ADVENTURE
                    || !mode.isSurvival();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Local player looks like they are still in a lobby/hub. */
    private static boolean selfInLobby(Minecraft mc) {
        var self = mc.player;
        if (self == null) return false;
        if (nonSurvivalMode(self.getUUID())) return true;
        if (self.isCreative() || self.isSpectator() || self.isInvulnerable()) return true;
        var a = self.getAbilities();
        if (a.invulnerable || a.instabuild) return true;
        return a.mayfly && a.flying && !self.isFallFlying();
    }

    // turn every module and HUD element off and leave nothing running: the menu key and every
    // other key stop answering, the HUD is unregistered, the tick handler goes quiet. For an
    // injected game the class loader is closed too, which releases the jar file.
    // The switched-off state is written to the active config unless "Save config" is off;
    // "Full reset config" (Full mode) deletes every saved config instead.
    // Full also removes the jar (and the recent files entry on Windows), Light just switches off.
    public static void wipe() {
        boolean full = destructMode == 0;
        boolean resetConfig = full && sdResetConfig;
        boolean keepConfig = !resetConfig && !sdSaveConfig;
        destructed = true;
        enabled = tbOn = autoMace = orbOn = slamOn = lungeEnabled = axeSpam = hitboxOn = reachOn = pearlOn = false;
        showFps = showCoords = showKeys = showSign = showModules = showTarget = showPlayers = false;
        // the HUD element is removed from the registry, not just hidden
        try {
            HudElementRegistry.removeElement(Identifier.fromNamespaceAndPath(Text.s("bG9zdHNreQ=="), Text.s("aW5mbw==")));
        } catch (Throwable ignored) {
        }
        detachTickHandler();
        // closing the menu saves once; silence that save when the config should be left untouched
        if (keepConfig) Store.mute();
        var mc = Minecraft.getInstance();
        mc.gui.setScreen(null);
        if (resetConfig) Store.resetAll();
        else if (!keepConfig) Store.save();
        if (full) {
            if (sdRemoveJar) {
                deleteModJar();
                unhideFromModMenu();
            }
            scrubGameFiles();
            if (sdClearExplorer) clearExplorer();
        }
        detachInjection();
        closeOwnLoader();
        Text.wipePool();
    }

    // Fabric events keep a strong reference to each listener, which in turn keeps our classes
    // alive. There is no unregister API in this Fabric version, so our two listeners are dropped
    // from the event's listener arrays and the invoker is rebuilt.
    private static void detachTickHandler() {
        try {
            Object event = ClientTickEvents.START_CLIENT_TICK;
            Class<?> type = event.getClass();
            Field phasesField = type.getDeclaredField(Text.s("cGhhc2Vz"));
            phasesField.setAccessible(true);
            for (Object phase : ((Map<?, ?>) phasesField.get(event)).values()) {
                Field listeners = phase.getClass().getDeclaredField(Text.s("bGlzdGVuZXJz"));
                listeners.setAccessible(true);
                Object[] arr = (Object[]) listeners.get(phase);
                Object[] keep = withoutOurs(arr);
                if (keep.length != arr.length) listeners.set(phase, keep);
            }
            Field handlersField = type.getDeclaredField(Text.s("aGFuZGxlcnM="));
            handlersField.setAccessible(true);
            Object[] handlers = (Object[]) handlersField.get(event);
            handlersField.set(event, withoutOurs(handlers));
            Method update = type.getDeclaredMethod(Text.s("dXBkYXRl"));
            update.setAccessible(true);
            update.invoke(event);
        } catch (Throwable ignored) {
        }
    }

    private static Object[] withoutOurs(Object[] arr) {
        List<Object> keep = new ArrayList<>();
        for (Object o : arr) if (o != tickHandler && o != hideHandler && o != reachHandler) keep.add(o);
        Object[] out = (Object[]) Array.newInstance(arr.getClass().getComponentType(), keep.size());
        return keep.toArray(out);
    }

    // the attach agent also holds the injected class loader; let it go so the client classes can be
    // collected and the jar is no longer pinned open
    private static void detachInjection() {
        try {
            Class<?> agent = Class.forName(Text.s("ZGV2Lmxvc3Rza3kuY29yZS5Ib29r"), false,
                    Core.class.getClassLoader().getParent());
            agent.getMethod(Text.s("ZGV0YWNo")).invoke(null);
        } catch (Throwable ignored) {
        }
    }

    // injected runs load the client from a URLClassLoader that holds the jar open; closing it lets
    // the file be deleted and leaves nothing of ours loaded in javaw. Mod installs use Fabric's own
    // loader, which is left alone.
    private static void closeOwnLoader() {
        ClassLoader cl = Core.class.getClassLoader();
        if (cl instanceof java.net.URLClassLoader url) {
            try {
                url.close();
            } catch (Exception ignored) {
            }
        }
    }

    // file name of the loaded jar, shown next to the remove option in the menu
    static String jarFileName() {
        Path jar = ownJar();
        if (jar != null) return jar.getFileName().toString();
        try {
            var container = FabricLoader.getInstance().getModContainer(Text.s("bG9zdHNreQ==")).orElse(null);
            if (container != null) {
                for (Path p : container.getOrigin().getPaths()) {
                    if (Files.isRegularFile(p) && p.getFileName().toString().endsWith(Text.s("Lmphcg=="))) {
                        return p.getFileName().toString();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return Text.s("bG9hZGVyIGphcg==");
    }

    // Windows only: wipe Explorer recent lists, jump lists, typed paths, common MRU registry
    // keys, and empty the Recycle Bin so screenshare / "recently deleted" is less likely to
    // surface the jar or config path. Runs detached; the game does not wait.
    private static void clearExplorer() {
        if (!System.getProperty(Text.s("b3MubmFtZQ=="), Text.s("")).toLowerCase().contains(Text.s("d2lu"))) return;
        try {
            new ProcessBuilder(Text.s("cG93ZXJzaGVsbC5leGU="), Text.s("LU5vUHJvZmlsZQ=="), Text.s("LU5vbkludGVyYWN0aXZl"),
                    Text.s("LUVuY29kZWRDb21tYW5k"), Text.s("JABFAHIAcgBvAHIAQQBjAHQAaQBvAG4AUAByAGUAZgBlAHIAZQBuAGMAZQA9ACcAUwBpAGwAZQBuAHQAbAB5AEMAbwBuAHQAaQBuAHUAZQAnAAoAJAByAD0ASgBvAGkAbgAtAFAAYQB0AGgAIAAkAGUAbgB2ADoAQQBQAFAARABBAFQAQQAgACcATQBpAGMAcgBvAHMAbwBmAHQAXABXAGkAbgBkAG8AdwBzAFwAUgBlAGMAZQBuAHQAJwAKAFIAZQBtAG8AdgBlAC0ASQB0AGUAbQAgAC0AUABhAHQAaAAgACgASgBvAGkAbgAtAFAAYQB0AGgAIAAkAHIAIAAnACoALgBsAG4AawAnACkAIAAtAEYAbwByAGMAZQAKAFIAZQBtAG8AdgBlAC0ASQB0AGUAbQAgAC0AUABhAHQAaAAgACgASgBvAGkAbgAtAFAAYQB0AGgAIAAkAHIAIAAnAEEAdQB0AG8AbQBhAHQAaQBjAEQAZQBzAHQAaQBuAGEAdABpAG8AbgBzAFwAKgAnACkAIAAtAEYAbwByAGMAZQAKAFIAZQBtAG8AdgBlAC0ASQB0AGUAbQAgAC0AUABhAHQAaAAgACgASgBvAGkAbgAtAFAAYQB0AGgAIAAkAHIAIAAnAEMAdQBzAHQAbwBtAEQAZQBzAHQAaQBuAGEAdABpAG8AbgBzAFwAKgAnACkAIAAtAEYAbwByAGMAZQAKACQAZQA9AEoAbwBpAG4ALQBQAGEAdABoACAAJABlAG4AdgA6AEwATwBDAEEATABBAFAAUABEAEEAVABBACAAJwBNAGkAYwByAG8AcwBvAGYAdABcAFcAaQBuAGQAbwB3AHMAXABFAHgAcABsAG8AcgBlAHIAJwAKAFIAZQBtAG8AdgBlAC0ASQB0AGUAbQAgAC0AUABhAHQAaAAgACgASgBvAGkAbgAtAFAAYQB0AGgAIAAkAGUAIAAnACoALgBkAGIAJwApACAALQBGAG8AcgBjAGUACgBDAGwAZQBhAHIALQBSAGUAYwB5AGMAbABlAEIAaQBuACAALQBGAG8AcgBjAGUAIAAtAEUAcgByAG8AcgBBAGMAdABpAG8AbgAgAFMAaQBsAGUAbgB0AGwAeQBDAG8AbgB0AGkAbgB1AGUACgAkAGsAZQB5AHMAPQBAACgACgAgACcASABLAEMAVQA6AFwAUwBvAGYAdAB3AGEAcgBlAFwATQBpAGMAcgBvAHMAbwBmAHQAXABXAGkAbgBkAG8AdwBzAFwAQwB1AHIAcgBlAG4AdABWAGUAcgBzAGkAbwBuAFwARQB4AHAAbABvAHIAZQByAFwAVAB5AHAAZQBkAFAAYQB0AGgAcwAnACwACgAgACcASABLAEMAVQA6AFwAUwBvAGYAdAB3AGEAcgBlAFwATQBpAGMAcgBvAHMAbwBmAHQAXABXAGkAbgBkAG8AdwBzAFwAQwB1AHIAcgBlAG4AdABWAGUAcgBzAGkAbwBuAFwARQB4AHAAbABvAHIAZQByAFwAUgB1AG4ATQBSAFUAJwAsAAoAIAAnAEgASwBDAFUAOgBcAFMAbwBmAHQAdwBhAHIAZQBcAE0AaQBjAHIAbwBzAG8AZgB0AFwAVwBpAG4AZABvAHcAcwBcAEMAdQByAHIAZQBuAHQAVgBlAHIAcwBpAG8AbgBcAEUAeABwAGwAbwByAGUAcgBcAFIAZQBjAGUAbgB0AEQAbwBjAHMAJwAsAAoAIAAnAEgASwBDAFUAOgBcAFMAbwBmAHQAdwBhAHIAZQBcAE0AaQBjAHIAbwBzAG8AZgB0AFwAVwBpAG4AZABvAHcAcwBcAEMAdQByAHIAZQBuAHQAVgBlAHIAcwBpAG8AbgBcAEUAeABwAGwAbwByAGUAcgBcAEMAbwBtAEQAbABnADMAMgBcAE8AcABlAG4AUwBhAHYAZQBQAGkAZABsAE0AUgBVACcALAAKACAAJwBIAEsAQwBVADoAXABTAG8AZgB0AHcAYQByAGUAXABNAGkAYwByAG8AcwBvAGYAdABcAFcAaQBuAGQAbwB3AHMAXABDAHUAcgByAGUAbgB0AFYAZQByAHMAaQBvAG4AXABFAHgAcABsAG8AcgBlAHIAXABDAG8AbQBEAGwAZwAzADIAXABMAGEAcwB0AFYAaQBzAGkAdABlAGQAUABpAGQAbABNAFIAVQAnACwACgAgACcASABLAEMAVQA6AFwAUwBvAGYAdAB3AGEAcgBlAFwATQBpAGMAcgBvAHMAbwBmAHQAXABXAGkAbgBkAG8AdwBzAFwAQwB1AHIAcgBlAG4AdABWAGUAcgBzAGkAbwBuAFwARQB4AHAAbABvAHIAZQByAFwAVQBzAGUAcgBBAHMAcwBpAHMAdAAnAAoAKQAKAGYAbwByAGUAYQBjAGgAKAAkAGsAIABpAG4AIAAkAGsAZQB5AHMAKQB7ACAAaQBmACgAVABlAHMAdAAtAFAAYQB0AGgAIAAkAGsAKQB7ACAAUgBlAG0AbwB2AGUALQBJAHQAZQBtACAALQBQAGEAdABoACAAJABrACAALQBSAGUAYwB1AHIAcwBlACAALQBGAG8AcgBjAGUAIAAtAEUAcgByAG8AcgBBAGMAdABpAG8AbgAgAFMAaQBsAGUAbgB0AGwAeQBDAG8AbgB0AGkAbgB1AGUAIAB9ACAAfQAKAA==")).start();
        } catch (Throwable ignored) {
        }
    }

    // drop the mod id out of logs, crash reports and the config folder. The game may still
    // have latest.log open; a failed write is ignored.
    private static void scrubGameFiles() {
        try {
            Path game = FabricLoader.getInstance().getGameDir();
            scrubDir(game.resolve(Text.s("bG9ncw==")));
            scrubDir(game.resolve(Text.s("Y3Jhc2gtcmVwb3J0cw==")));
            Path cfg = FabricLoader.getInstance().getConfigDir();
            Files.deleteIfExists(cfg.resolve(Text.s("bG9zdHNreS5wcm9wZXJ0aWVz")));
            Path dir = cfg.resolve(Text.s("bG9zdHNreQ=="));
            if (Files.isDirectory(dir)) {
                try (var stream = Files.list(dir)) {
                    stream.forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} });
                }
                Files.deleteIfExists(dir);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void scrubDir(Path dir) {
        if (!Files.isDirectory(dir)) return;
        try (var stream = Files.list(dir)) {
            stream.forEach(p -> {
                try {
                    if (!Files.isRegularFile(p) || Files.size(p) > 8_000_000) return;
                    String name = p.getFileName().toString().toLowerCase();
                    if (!(name.endsWith(Text.s("LmxvZw==")) || name.endsWith(Text.s("LnR4dA==")) || name.endsWith(Text.s("Lmpzb24=")))) return;
                    String raw = Files.readString(p);
                    String needle = Text.s("bG9zdHNreQ==");
                    if (!raw.toLowerCase().contains(needle)) return;
                    StringBuilder out = new StringBuilder();
                    for (String line : raw.split("\n", -1)) {
                        if (line.toLowerCase().contains(needle)) continue;
                        if (out.length() > 0) out.append('\n');
                        out.append(line);
                    }
                    Files.writeString(p, out.toString());
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    // delete the loaded jar. Normally that is the mods folder copy; when the jar was injected into
    // a running game instead, it is wherever it was started from.
    private static void deleteModJar() {
        Path jar = ownJar();
        if (jar != null) deleteJar(jar);
    }

    // the jar this code was loaded from, if any (dev runs load from a classes folder)
    private static Path ownJar() {
        try {
            var src = Core.class.getProtectionDomain().getCodeSource();
            if (src != null) {
                Path p = Path.of(src.getLocation().toURI());
                if (Files.isRegularFile(p) && p.getFileName().toString().endsWith(Text.s("Lmphcg=="))) {
                    return p.toAbsolutePath();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void deleteJar(Path jar) {
        // Overwrite contents first so undelete / "recently deleted" recovery is less useful,
        // then force-delete. Retries on a background thread if the file is still locked.
        try {
            if (Files.isRegularFile(jar)) {
                long size = Files.size(jar);
                byte[] zeros = new byte[(int) Math.min(size, 1024 * 1024)];
                try (var out = Files.newOutputStream(jar, java.nio.file.StandardOpenOption.WRITE,
                        java.nio.file.StandardOpenOption.TRUNCATE_EXISTING)) {
                    long left = size;
                    while (left > 0) {
                        int n = (int) Math.min(left, zeros.length);
                        out.write(zeros, 0, n);
                        left -= n;
                    }
                    out.flush();
                } catch (Exception ignored) {
                }
            }
            Files.deleteIfExists(jar);
        } catch (Exception ignored) {
        }
        if (!Files.exists(jar)) return;
        jar.toFile().deleteOnExit();
        Thread t = new Thread(() -> {
            for (int i = 0; i < 120 && Files.exists(jar); i++) {
                try {
                    Files.deleteIfExists(jar);
                } catch (Exception ignored) {
                }
                if (Files.exists(jar)) {
                    try {
                        Thread.sleep(500);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }, Text.s("Y2xlYW51cA==")); // generic thread name, not branded
        t.setDaemon(true);
        t.start();
    }

    // Mod Menu has no API for hiding a mod, but it keeps its own list of hidden ids in
    // config/modmenu.json. Add ours there so the client does not show up in the mod list.
    static void hideFromModMenu() {
        if (!FabricLoader.getInstance().isModLoaded(Text.s("bW9kbWVudQ=="))) return;
        Path file = FabricLoader.getInstance().getConfigDir().resolve(Text.s("bW9kbWVudS5qc29u"));
        try {
            JsonObject root;
            if (Files.isRegularFile(file)) {
                try (var in = Files.newBufferedReader(file)) {
                    var el = JsonParser.parseReader(in);
                    root = el != null && el.isJsonObject() ? el.getAsJsonObject() : new JsonObject();
                }
            } else {
                root = new JsonObject();
            }
            JsonArray hidden = root.has(Text.s("aGlkZGVuX21vZHM=")) && root.get(Text.s("aGlkZGVuX21vZHM=")).isJsonArray()
                    ? root.getAsJsonArray(Text.s("aGlkZGVuX21vZHM=")) : new JsonArray();
            for (var e : hidden) {
                if (e.isJsonPrimitive() && e.getAsString().equals(Text.s("bG9zdHNreQ=="))) return;
            }
            hidden.add(Text.s("bG9zdHNreQ=="));
            root.add(Text.s("aGlkZGVuX21vZHM="), hidden);
            Files.createDirectories(file.getParent());
            try (var out = Files.newBufferedWriter(file)) {
                new GsonBuilder().setPrettyPrinting().create().toJson(root, out);
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    // full self destruct with the jar gone: drop our id from modmenu.json too, so the file does
    // not keep a "lostsky" string behind
    static void unhideFromModMenu() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(Text.s("bW9kbWVudS5qc29u"));
        if (!Files.isRegularFile(file)) return;
        try {
            JsonObject root;
            try (var in = Files.newBufferedReader(file)) {
                var el = JsonParser.parseReader(in);
                root = el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
            }
            if (root == null || !root.has(Text.s("aGlkZGVuX21vZHM=")) || !root.get(Text.s("aGlkZGVuX21vZHM=")).isJsonArray()) return;
            JsonArray hidden = root.getAsJsonArray(Text.s("aGlkZGVuX21vZHM="));
            JsonArray out = new JsonArray();
            boolean changed = false;
            for (var e : hidden) {
                if (e.isJsonPrimitive() && e.getAsString().equals(Text.s("bG9zdHNreQ=="))) changed = true;
                else out.add(e);
            }
            if (!changed) return;
            root.add(Text.s("aGlkZGVuX21vZHM="), out);
            try (var w = Files.newBufferedWriter(file)) {
                new GsonBuilder().setPrettyPrinting().create().toJson(root, w);
            }
        } catch (Throwable ignored) {
        }
    }

    // every automated action goes through the real key binding, like a physical key press
    private static void press(Minecraft mc, KeyMapping key) {
        KeyMapping.click(KeyMappingHelper.getBoundKeyOf(key));
        if (key == mc.options.keyAttack) lungeClickAt = System.currentTimeMillis(); // lights up LMB in the keystroke HUD
    }

    // true if the player would touch the ground within the next couple of ticks
    private static boolean landingSoon(Minecraft mc) {
        if (mc.level == null) return true;
        var p = mc.player;
        double dy = Math.min(p.getDeltaMovement().y, -0.1) * 2.5;
        return !mc.level.noCollision(p, p.getBoundingBox().move(0, dy, 0));
    }

    // second half of the stun slam: swap to the mace and click the moment the crosshair is on the
    // same player. If the aim slipped it keeps trying for a few ticks, but it gives up as soon as
    // the smash could no longer connect (landed, too little fall, target gone), never swinging blind.
    private boolean slamTick(Minecraft mc) {
        if (slamStage == 0) return false;
        Player target = slamTarget;
        if (mc.player == null || mc.gameMode == null || target == null || !target.isAlive()
                || mc.gui.screen() != null || mc.player.isUsingItem()
                || !isFalling(mc) || slamStage > SLAM_WINDOW) {
            slamStage = 0;
            slamTarget = null;
            return false; // normal logic switches back to the old slot
        }
        EntityHitResult ch = combatHit(mc);
        boolean aimed = ch != null && ch.getEntity() == target;
        if (!aimed) {
            if (landingSoon(mc)) {
                slamStage = 0;
                slamTarget = null;
            } else {
                slamStage++; // wait one more tick for the aim to come back
            }
            return false;
        }
        int mace = findSlot(mc, s -> s.is(Items.MACE));
        slamStage = 0;
        slamTarget = null;
        if (mace == -1) return false;
        if (returnSlot == -1) returnSlot = mc.player.getInventory().getSelectedSlot();
        mc.player.getInventory().setSelectedSlot(mace);
        press(mc, mc.options.keyAttack);
        maceLockout = 10;
        lockout = SLAM_LOCKOUT;
        return true;
    }


    // Effective combat range used by assists when Reach is on, otherwise vanilla 3.0
    private static double combatRange() {
        return reachOn ? Math.max(3.0, reachDist / 10.0) : 3.0;
    }

    private static double combatExpand() {
        return hitboxOn ? Math.max(0.0, hitboxExpand / 10.0) : 0.0;
    }

    // Prefer the game's own crosshair when it already lands on a valid target inside range.
    // Otherwise (or when hitboxes are expanded) do a longer ray with inflated AABBs so
    // TriggerBot / AutoMace / etc. can see targets the vanilla pick misses.
    private static EntityHitResult combatHit(Minecraft mc) {
        return combatHit(mc, false);
    }

    // ignoreSafezone: triggerbot still acquires targets in spawn / lobby flags.
    private static EntityHitResult combatHit(Minecraft mc, boolean ignoreSafezone) {
        if (mc.player == null || mc.level == null) return null;
        double range = combatRange();
        // a little extra width so the triggerbot still connects when the crosshair is on the body, not the exact pixel
        double expand = combatExpand() + 0.2;
        EntityHitResult found = pickExpanded(mc, range, expand, ignoreSafezone);
        if (found != null && !blocked(found.getEntity(), ignoreSafezone)) return found;
        if (mc.hitResult instanceof EntityHitResult eh) {
            Entity e = eh.getEntity();
            if (e != null && e.isAlive() && e != mc.player && !blocked(e, ignoreSafezone)) {
                double d = eh.getLocation().distanceTo(mc.player.getEyePosition());
                if (d <= range + 0.05) return eh;
            }
        }
        return null;
    }

    private static boolean blocked(Entity e, boolean ignoreSafezone) {
        return ignoreSafezone ? triggerBlocked(e) : immune(e);
    }

    // Ray from the player's eyes through the look vector; first entity whose inflated AABB
    // intersects the segment wins. Mirrors the idea of ProjectileUtil.getEntityHitResult
    // without depending on a specific intermediary name.
    private static EntityHitResult pickExpanded(Minecraft mc, double range, double expand) {
        return pickExpanded(mc, range, expand, false);
    }

    private static EntityHitResult pickExpanded(Minecraft mc, double range, double expand, boolean ignoreSafezone) {
        Vec3 start = mc.player.getEyePosition();
        Vec3 look = mc.player.getViewVector(1.0F);
        Vec3 end = start.add(look.scale(range));
        try {
            var block = mc.level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            if (block.getType() != HitResult.Type.MISS) {
                end = block.getLocation();
                range = Math.max(0.0, start.distanceTo(end));
            }
        } catch (Throwable ignored) {
        }
        AABB search = new AABB(start, end).inflate(expand + 1.0);

        Entity best = null;
        Vec3 bestLoc = null;
        double bestDist = range + 0.001;

        for (Entity e : mc.level.getEntities(mc.player, search, ent ->
                ent != null && ent.isAlive() && ent.isPickable() && !ent.isSpectator() && !blocked(ent, ignoreSafezone))) {
            AABB box = e.getBoundingBox().inflate(expand);
            var opt = box.clip(start, end);
            if (opt.isPresent()) {
                Vec3 hit = opt.get();
                double d = start.distanceTo(hit);
                if (d < bestDist) {
                    bestDist = d;
                    best = e;
                    bestLoc = hit;
                }
            }
        }
        if (best == null) return null;
        return new EntityHitResult(best, bestLoc);
    }

    // Writes the extended reach into the vanilla attribute and grows live bounding boxes,
    // then if the normal crosshair still missed, hits the expanded target ourselves.
    private static double savedReach = -1;
    private static boolean swungThisTick = false;
    private static void applyReach(Minecraft mc) {
        if (mc.player == null) return;
        try {
            Class<?> attrs = Class.forName("net.minecraft.world.entity.ai.attributes.Attributes");
            Object key = null;
            for (Field f : attrs.getDeclaredFields()) {
                f.setAccessible(true);
                String n = f.getName().toUpperCase();
                if (n.contains("ENTITY_INTERACTION") || n.equals("ATTACK_RANGE")) {
                    key = f.get(null);
                    break;
                }
            }
            if (key == null) return;
            Method get = null;
            for (Method m : mc.player.getClass().getMethods()) {
                if (m.getName().equals("getAttribute") && m.getParameterCount() == 1) { get = m; break; }
            }
            if (get == null) return;
            Object inst = get.invoke(mc.player, key);
            if (inst == null) return;
            Method getBase = inst.getClass().getMethod("getBaseValue");
            Method setBase = inst.getClass().getMethod("setBaseValue", double.class);
            if (reachOn) {
                if (savedReach < 0) savedReach = (Double) getBase.invoke(inst);
                setBase.invoke(inst, Math.max(3.0, reachDist / 10.0));
            } else if (savedReach >= 0) {
                setBase.invoke(inst, savedReach);
                savedReach = -1;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void expandWorldHitboxes(Minecraft mc) {
        if (!hitboxOn || mc.player == null || mc.level == null) return;
        double ex = Math.max(0.0, hitboxExpand / 10.0);
        if (ex <= 0) return;
        AABB area = mc.player.getBoundingBox().inflate(48.0);
        for (Entity e : mc.level.getEntities(mc.player, area, ent -> ent != null && ent.isAlive() && !ent.isSpectator())) {
            double x = e.getX(), y = e.getY(), z = e.getZ();
            double hw = e.getBbWidth() / 2.0 + ex;
            double top = y + e.getBbHeight() + ex;
            e.setBoundingBox(new AABB(x - hw, y, z - hw, x + hw, top, z + hw));
        }
    }

    private static void syncCrosshair(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (!hitboxOn && !reachOn) return;
        if (mc.gui.screen() != null) return;
        double range = reachOn ? Math.max(3.0, reachDist / 10.0) : 3.0;
        double expand = hitboxOn ? Math.max(0.0, hitboxExpand / 10.0) : 0.0;
        EntityHitResult hit = pickExpanded(mc, range, expand);
        if (hit == null || hit.getEntity() == null) return;
        boolean vanilla = mc.hitResult instanceof EntityHitResult eh && eh.getEntity() == hit.getEntity();
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
            double bd = mc.hitResult.getLocation().distanceTo(mc.player.getEyePosition());
            if (bd + 0.05 < hit.getLocation().distanceTo(mc.player.getEyePosition())) return;
        }
        mc.hitResult = hit;
        if (vanilla || mc.player.isUsingItem() || !mc.options.keyAttack.isDown()) return;
        if (!(hit.getEntity() instanceof LivingEntity living) || living instanceof ArmorStand) return;
        if (immune(living)) return;
        if (mc.player.getAttackStrengthScale(0.0F) < 0.8F) return;
        if (swungThisTick) return;
        mc.gameMode.attack(mc.player, living);
        mc.player.swing(InteractionHand.MAIN_HAND);
        swungThisTick = true;
    }

    // the target is close enough that it will still be in reach after a tick of movement from both sides
    private static boolean canHit(Minecraft mc, EntityHitResult hit) {
        double max = combatRange() - HIT_MARGIN;
        return hit.getLocation().distanceTo(mc.player.getEyePosition()) <= max;
    }

    @Override
    public void onInitializeClient() {
        if (initialized) return;
        initialized = true;
        Store.load();
        if (pearlKey == GLFW.GLFW_KEY_UNKNOWN) pearlKey = GLFW.GLFW_KEY_Z;
        hideFromModMenu();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Text.s("bG9zdHNreQ=="), Text.s("aW5mbw==")), (g, tracker) -> Overlay.draw(g));
        // menu key, keys and modules are polled from the window directly instead of going through
        // Minecraft key mappings, so they behave the same in a normal mod install and after an
        // injection. After a self destruct the whole handler goes quiet.
        tickHandler = mc -> {
            if (destructed) return;
            swungThisTick = false;
            applyReach(mc);
            expandWorldHitboxes(mc);
            var win = mc.getWindow();
            if (win == null) return;
            boolean inMenu = mc.gui.screen() instanceof Menu;

            boolean menu = down(win, menuKey);
            if (menu && !menuWas) {
                if (Menu.justBoundMenuKey) Menu.justBoundMenuKey = false;
                else if (inMenu) ((Menu) mc.gui.screen()).onClose();
                else if (mc.gui.screen() == null) mc.gui.setScreen(new Menu());
            }
            menuWas = menu;

            boolean destruct = down(win, destructKey);
            if (destruct && !destructWas) wipe();
            destructWas = destruct;

            boolean trigger = down(win, triggerKey);
            if (trigger && !triggerWas && mc.gui.screen() == null) tbOn = !tbOn;
            triggerWas = trigger;

            boolean lungeHeld = down(win, lungeKey);
            boolean lunge = lungeHeld && !lungeWas && mc.gui.screen() == null;
            lungeWas = lungeHeld;
            boolean pearlHeld = down(win, pearlKey);
            boolean pearl = pearlHeld && !pearlWas && mc.gui.screen() == null;
            pearlWas = pearlHeld;
            if (pearl) {
                pearlOn = !pearlOn;
                pearlStage = 0;
                pearlTimer = 0;
                pearlReturnSlot = -1;
                pearlOwnerId = -1;
            }
            if (lungeTick(mc, lunge, lungeHeld)) return;
            if (pearlBusy(mc)) return;
            if (slamTick(mc)) return;
            tick(mc);
            maceTick(mc);
            swordTick(mc);
            orbTick(mc);
        };
        ClientTickEvents.START_CLIENT_TICK.register(tickHandler);

        reachHandler = mc -> {
            if (destructed) return;
            applyReach(mc);
            expandWorldHitboxes(mc);
            syncCrosshair(mc);
            pearlCatch(mc);
        };
        ClientTickEvents.END_CLIENT_TICK.register(reachHandler);

        // Mod Menu rewrites its config whenever a setting is changed there, so re-check now and then
        hideHandler = mc -> {
            if (++hideTicks % 100 == 0) hideFromModMenu();
        };
        ClientTickEvents.START_CLIENT_TICK.register(hideHandler);
    }

    private static ClientTickEvents.StartTick tickHandler, hideHandler;
    private static ClientTickEvents.EndTick reachHandler;

    private static boolean menuWas, triggerWas, destructWas, lungeWas, pearlWas;

    private static boolean down(Window win, int key) {
        if (win == null || key == GLFW.GLFW_KEY_UNKNOWN) return false;
        if (key <= -2) return GLFW.glfwGetMouseButton(win.handle(), -2 - key) == GLFW.GLFW_PRESS;
        return key > 0 && InputConstants.isKeyDown(win, key);
    }

    // mouse buttons are stored as -2 (left), -3 (right), -4 (middle), ... so they can live in the
    // same int as the keyboard codes
    static int mouse(int button) {
        return -2 - button;
    }

    private int hideTicks = 0;

    private void tick(Minecraft mc) {
        if (lockout > 0) lockout--;

        if (mc.player == null || mc.gameMode == null) {
            returnSlot = -1;
            waited = 0;
            return;
        }

        // not pointing at a blocking player (shield broke, lowered, or looked away)
        EntityHitResult hit = combatHit(mc);
        if (!enabled || mc.gui.screen() != null
                || mc.player.isUsingItem()
                || hit == null
                || !(hit.getEntity() instanceof Player target)
                || !target.isAlive()
                || !target.isBlocking()
                || immune(target)
                || !isFacingMe(target, mc.player)) {
            // switch back at once if the shield is down, but ignore a brief aim slip
            if (lastTarget == null || !lastTarget.isAlive() || !lastTarget.isBlocking()
                    || !enabled || ++offTarget >= 3) {
                switchBack(mc);
                lastTarget = null;
            }
            waited = 0;
            blockTicks = 0;
            return;
        }

        if (target != lastTarget) {
            lockout = 0; // new target, no leftover wait
            blockTicks = 0;
        }
        lastTarget = target;
        offTarget = 0;
        blockTicks++;
        if (blockTicks <= shieldTicks) return; // shield must have been up for a while first

        if (!mc.player.getMainHandItem().is(ItemTags.AXES)) {
            if (!swapOn) return;
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).is(ItemTags.AXES)) {
                    if (returnSlot == -1) returnSlot = mc.player.getInventory().getSelectedSlot();
                    mc.player.getInventory().setSelectedSlot(i);
                    swapAt = System.currentTimeMillis();
                    break;
                }
            }
            if (!mc.player.getMainHandItem().is(ItemTags.AXES)) return;
        }

        boolean falling = isFalling(mc);
        // no delay while falling, there is only a tick or so to land the hit
        long now = System.currentTimeMillis();
        if (now - swapAt < swapDelay) return;
        if (axeSpam ? now < nextAxeAt : lockout > 0) return;
        if (!falling && waited++ < delayTicks) return;

        int mace = slamOn && falling && mc.player.fallDistance > 1.5F
                ? findSlot(mc, s -> s.is(Items.MACE)) : -1;
        if (mace != -1) {
            // stun slam: axe and mace go out in the same tick, back to back (well under 1 ms apart),
            // so the shield is already down on the server when the mace lands
            mc.gameMode.attack(mc.player, target);
            mc.player.swing(InteractionHand.MAIN_HAND);
            if (returnSlot == -1) returnSlot = mc.player.getInventory().getSelectedSlot();
            mc.player.getInventory().setSelectedSlot(mace);
            mc.gameMode.attack(mc.player, target);
            mc.player.swing(InteractionHand.MAIN_HAND);
            lungeClickAt = System.currentTimeMillis();
            maceLockout = 10;
            lockout = SLAM_LOCKOUT;
        } else {
            press(mc, mc.options.keyAttack);
            lockout = AXE_LOCKOUT; // just long enough for the server to drop the shield
        }
        waited = 0;
        nextAxeAt = now + spamDelay;
        if (axeSpam) lockout = 0;
    }

    // swap to spear and jab, then swap back on the next tick.
    // Holding the key spams it: every jab waits until the held item's cooldown is charged
    // (and the spear is off cooldown) before swapping, so nothing is wasted.
    private boolean lungeTick(Minecraft mc, boolean pressed, boolean held) {
        if (mc.player == null) {
            lungeTicks = 0;
            return false;
        }
        if (lungeTicks > 0) {
            mc.player.getInventory().setSelectedSlot(lungeReturn);
            lungeTicks = 0;
            return true;
        }
        boolean spamming = lungeSpam && held;
        if (!lungeEnabled || !(pressed || spamming)
                || mc.gui.screen() != null || mc.player.isUsingItem()) return false;
        int spear = findSlot(mc, s -> s.is(ItemTags.SPEARS));
        if (spear == -1) return false;
        if (spamming) {
            if (mc.player.getAttackStrengthScale(0.0F) < lungeCd / 100.0F) return false;
            if (mc.player.getCooldowns().isOnCooldown(mc.player.getInventory().getItem(spear))) return false;
        }
        switchBack(mc);
        lungeReturn = mc.player.getInventory().getSelectedSlot();
        mc.player.getInventory().setSelectedSlot(spear);
        press(mc, mc.options.keyAttack);
        lungeTicks = 1;
        return true;
    }

    // Macecore trailer catch: throw a pearl on any look, wait a couple of ticks, then a wind charge
    // on that same yaw with the pitch that meets the pearl. Camera pitch is restored right after.
    private boolean pearlBusy(Minecraft mc) {
        return pearlOn && pearlStage > 0;
    }

    private void pearlCatch(Minecraft mc) {
        if (!pearlOn || mc.player == null || mc.level == null || mc.gameMode == null
                || mc.gui.screen() != null) {
            if (pearlStage != 0) resetPearlCatch(mc);
            return;
        }

        // Stage 0: any freshly thrown pearl owned by the local player
        if (pearlStage == 0) {
            ThrownEnderpearl pearl = findOwnPearl(mc, 48.0);
            if (pearl == null) return;
            // Pearl just left the hand
            if (pearl.tickCount > 6) return;
            int charge = findSlot(mc, Core::isWindCharge);
            if (charge < 0) return;
            pearlOwnerId = pearl.getId();
            pearlReturnSlot = mc.player.getInventory().getSelectedSlot();
            pearlReturnPitch = mc.player.getXRot();
            pearlThrowYaw = mc.player.getYRot();
            pearlStage = 1;
            // Macecore timing: a couple of ticks so the pearl clears the hand, then the charge goes out on the same look.
            pearlTimer = 2;
            return;
        }

        ThrownEnderpearl pearl = null;
        if (pearlOwnerId >= 0) {
            Entity e = mc.level.getEntity(pearlOwnerId);
            if (e instanceof ThrownEnderpearl tep && tep.isAlive()) pearl = tep;
        }

        if (pearlStage == 1) {
            if (pearl == null) {
                resetPearlCatch(mc);
                return;
            }
            if (pearlTimer > 0) {
                pearlTimer--;
                return;
            }
            int charge = findSlot(mc, Core::isWindCharge);
            if (charge < 0) {
                resetPearlCatch(mc);
                return;
            }
            mc.player.getInventory().setSelectedSlot(charge);
            // Same as the macecore trailer: keep the throw yaw, only set the pitch that meets the pearl, then throw.
            float pitch = solveCatchPitch(mc.player, pearl, pearlThrowYaw);
            look(mc.player, pearlThrowYaw, pitch);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            pearlStage = 2;
            pearlTimer = 2;
            return;
        }

        if (pearlStage == 2) {
            if (pearlTimer > 0) {
                pearlTimer--;
                return;
            }
            look(mc.player, pearlThrowYaw, pearlReturnPitch);
            if (pearlReturnSlot >= 0 && pearlReturnSlot < 9) {
                mc.player.getInventory().setSelectedSlot(pearlReturnSlot);
            }
            resetPearlCatch(mc);
        }
    }

    private void resetPearlCatch(Minecraft mc) {
        pearlStage = 0;
        pearlTimer = 0;
        pearlOwnerId = -1;
        pearlReturnSlot = -1;
    }

    private static boolean isWindCharge(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key != null && key.getPath().contains("wind_charge");
    }

    /** Newest pearl owned by the local player within range. */
    private static ThrownEnderpearl findOwnPearl(Minecraft mc, double range) {
        AABB area = mc.player.getBoundingBox().inflate(range);
        ThrownEnderpearl best = null;
        int bestTicks = Integer.MAX_VALUE;
        for (ThrownEnderpearl pearl : mc.level.getEntitiesOfClass(ThrownEnderpearl.class, area, ThrownEnderpearl::isAlive)) {
            if (pearl.getOwner() != mc.player) continue;
            if (pearl.tickCount < bestTicks) {
                bestTicks = pearl.tickCount;
                best = pearl;
            }
        }
        return best;
    }

    /**
     * Simulate pearl motion (gravity 0.03, drag 0.99 — same as throwable projectiles)
     * for {@code ticks} steps and aim at that point so horizontal throws still intercept.
     */
    private static Vec3 predictPearlPos(ThrownEnderpearl pearl, int ticks) {
        double x = pearl.getX();
        double y = pearl.getY() + pearl.getBbHeight() * 0.5;
        double z = pearl.getZ();
        Vec3 v = pearl.getDeltaMovement();
        double vx = v.x, vy = v.y, vz = v.z;
        for (int i = 0; i < ticks; i++) {
            x += vx;
            y += vy;
            z += vz;
            // throwable projectile physics
            vx *= 0.99;
            vy = vy * 0.99 - 0.03;
            vz *= 0.99;
        }
        return new Vec3(x, y, z);
    }

    /**
     * Pitch for a wind charge thrown along {@code yaw} (the pearl's throw direction) that meets the pearl.
     * The charge flies straight at 1.5; the pearl arcs (drag 0.99, gravity 0.03). Same idea as Macecore's solver.
     */
    private static float solveCatchPitch(Player player, ThrownEnderpearl pearl, float yaw) {
        Vec3 eye = player.getEyePosition();
        Vec3 mot = player.getDeltaMovement();
        double yawRad = Math.toRadians(yaw);
        double lookX = -Math.sin(yawRad);
        double lookZ = Math.cos(yawRad);
        float bestPitch = player.getXRot();
        double best = Double.MAX_VALUE;
        for (int t = 1; t <= 24; t++) {
            Vec3 at = predictPearlPos(pearl, t);
            double dx = at.x - eye.x - mot.x * t;
            double dy = at.y - eye.y - mot.y * t;
            double dz = at.z - eye.z - mot.z * t;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(1.0E-6, horiz)));
            double pr = Math.toRadians(pitch);
            double cos = Math.cos(pr);
            double px = eye.x + (lookX * cos * 1.5 + mot.x) * t;
            double py = eye.y + (-Math.sin(pr) * 1.5 + mot.y) * t;
            double pz = eye.z + (lookZ * cos * 1.5 + mot.z) * t;
            double err = at.distanceTo(new Vec3(px, py, pz));
            double score = err + t * 0.002;
            if (score < best) {
                best = score;
                bestPitch = pitch;
            }
        }
        return Math.clamp(bestPitch, -90.0F, 90.0F);
    }

    private static void look(Player player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yRotO = yaw;
        player.xRotO = pitch;
        player.setYHeadRot(yaw);
    }

    private static int findSlot(Minecraft mc, Predicate<ItemStack> match) {
        for (int i = 0; i < 9; i++) {
            if (match.test(mc.player.getInventory().getItem(i))) return i;
        }
        return -1;
    }

    private static boolean isFalling(Minecraft mc) {
        return mc.player.fallDistance > 1.5 && !mc.player.onGround() && !mc.player.isFallFlying();
    }

    // holding a mace, falling, aiming at someone: smash
    private void maceTick(Minecraft mc) {
        if (maceLockout > 0) {
            maceLockout--;
            return;
        }
        EntityHitResult hit = combatHit(mc);
        if (!autoMace || mc.player == null || mc.gameMode == null
                || mc.gui.screen() != null
                || mc.player.isUsingItem()
                || !mc.player.getMainHandItem().is(Items.MACE)
                || !isFalling(mc)
                || hit == null
                || !(hit.getEntity() instanceof LivingEntity target)
                || !maceValid(target)
                || !target.isAlive()
                || immune(target)
                || (target instanceof Player p && p.isBlocking() && isFacingMe(p, mc.player))) {
            return;
        }
        press(mc, mc.options.keyAttack);
        maceLockout = 10;
    }

    // hold left click with an end crystal: place on obsidian/bedrock, then break
    private void orbTick(Minecraft mc) {
        if (!orbOn || mc.player == null || mc.level == null || mc.gameMode == null
                || mc.gui.screen() != null || !mc.options.keyAttack.isDown()
                || !isOrbItem(mc.player.getMainHandItem())) {
            orbWait = 0;
            return;
        }
        if (orbWait > 0) {
            orbWait--;
            return;
        }
        if (mc.hitResult instanceof EntityHitResult e && isOrb(e.getEntity())) {
            press(mc, mc.options.keyAttack);
            orbWait = placeDelay;
        } else if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
            var state = mc.level.getBlockState(BlockPos.containing(mc.hitResult.getLocation()));
            if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK)) {
                press(mc, mc.options.keyUse);
                orbWait = breakDelay;
            }
        }
    }

    private static boolean isOrb(Entity e) {
        return e != null && ORB_ID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
    }

    private static boolean isOrbItem(ItemStack stack) {
        return !stack.isEmpty() && ORB_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static boolean maceValid(LivingEntity e) {
        if (e instanceof Player || e instanceof ArmorStand) return macePlayers;
        MobCategory c = e.getType().getCategory();
        return (maceMobs && c == MobCategory.MONSTER) || (maceAnimals && c == MobCategory.CREATURE);
    }

    private static boolean validTarget(Minecraft mc, Entity e) {
        if (e == null || !e.isAlive() || e == mc.player) return false;
        if (e instanceof Player || e instanceof ArmorStand) return tbPlayers;
        if (isOrb(e)) return tbOrb;
        if (!(e instanceof LivingEntity)) return false;
        MobCategory c = e.getType().getCategory();
        return (tbMobs && c == MobCategory.MONSTER) || (tbAnimals && c == MobCategory.CREATURE);
    }

    private void swordTick(Minecraft mc) {
        var held = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
        EntityHitResult hit = combatHit(mc, true);
        // When reach is on, allow the module range up to the extended distance; otherwise keep the TB slider.
        double maxRange = reachOn ? combatRange() : tbRange / 10.0;
        if (!tbOn || mc.player == null || mc.gameMode == null
                || mc.gui.screen() != null
                || (mc.player.isUsingItem() && !tbWhenEating)
                || returnSlot != -1
                || !(held.is(ItemTags.SWORDS) || (tbAxe && held.is(ItemTags.AXES)))
                || hit == null
                || !validTarget(mc, hit.getEntity())
                || triggerBlocked(hit.getEntity())
                || hit.getLocation().distanceTo(mc.player.getEyePosition()) > maxRange
                || (hit.getEntity() instanceof Player p && p.isBlocking() && isFacingMe(p, mc.player))) {
            swordWaited = 0;
            tbSeen = null;
            return;
        }
        Entity target = hit.getEntity();
        long now = System.currentTimeMillis();
        // ghost timing: a new target gets a short, random reaction time before the first click
        if (target != tbSeen) {
            tbSeen = target;
            tbSeenAt = now;
            tbReactAt = tbHuman ? (long) (Math.random() * Math.max(0, tbReact)) : 0;
        }

        // hit mode. Water, ladders and flying never crit, so those hit normally.
        boolean air = airborneForCrit(mc);
        boolean rising = air && mc.player.fallDistance <= 0.0F;
        switch (hitMode) {
            case 1 -> { if (!air || rising) return; }                       // only crits
            case 2 -> { if (rising) return; }                               // prioritize crits: wait out the rise
            case 3 -> { if (rising || (!air && !mc.player.isSprinting())) return; } // crits, otherwise sprint hits
            default -> { }
        }

        switch (clickMode) {
            case 0 -> { if (mc.player.getAttackStrengthScale(0.0F) < tbCdRoll) return; }
            case 1 -> { if (now < tbNextClick) return; }
            case 2 -> { if (swordWaited++ < tbDelay) return; }
            default -> { if (mc.player.getAttackStrengthScale(pingTicks(mc)) < tbCdRoll) return; } // server cooldown
        }
        if (tbHuman && now - tbSeenAt < tbReactAt) return;
        if (tbMiss > 0 && Math.random() * 100.0 < tbMiss) return;

        boolean aimed = mc.hitResult instanceof EntityHitResult eh && eh.getEntity() == target;
        // a key press only hits what the vanilla crosshair sees; anything the expanded ray found is a direct attack
        if (tbSimulate && aimed && !mc.player.isUsingItem()) {
            press(mc, mc.options.keyAttack);
        } else {
            mc.gameMode.attack(mc.player, target);
            mc.player.swing(InteractionHand.MAIN_HAND);
            lungeClickAt = System.currentTimeMillis();
        }
        swungThisTick = true;
        swordWaited = 0;
        tbLastClick = now;
        // CPS mode gets a little spread too, so the clicks never land on an exact rhythm
        double jitter = tbHuman ? 0.85 + Math.random() * 0.30 : 1.0;
        tbNextClick = now + (long) (1000.0 / Math.max(1, tbRate) * jitter);
        int lo = Math.min(tbCdMin, tbCdMax), hi = Math.max(tbCdMin, tbCdMax);
        tbCdRoll = (lo + (float) Math.random() * (hi - lo)) / 100.0F;
    }

    // one way trip to the server, in ticks, so the cooldown is judged where the server will see the hit
    private static float pingTicks(Minecraft mc) {
        var conn = mc.getConnection();
        var info = conn == null ? null : conn.getPlayerInfo(mc.player.getUUID());
        return info == null ? 0.0F : info.getLatency() / 100.0F;
    }

    // true while a jump could still turn into a crit (in the air, no crit-blocking state)
    private static boolean airborneForCrit(Minecraft mc) {
        var p = mc.player;
        return !p.onGround() && !p.isInWater() && !p.onClimbable() && !p.isPassenger()
                && !p.isFallFlying() && !p.getAbilities().flying
                && !p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
    }

    private void switchBack(Minecraft mc) {
        if (returnSlot == -1) return;
        mc.player.getInventory().setSelectedSlot(returnSlot);
        returnSlot = -1;
    }

    // A shield only blocks from the front
    private static boolean isFacingMe(Player target, Player me) {
        Vec3 look = target.getViewVector(1.0F).multiply(1, 0, 1).normalize();
        Vec3 toMe = me.position().subtract(target.position()).multiply(1, 0, 1).normalize();
        return look.dot(toMe) >= 0;
    }
}
