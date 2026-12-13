package dev.lostsky.core;

import java.lang.instrument.Instrumentation;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

// Loaded into the running game by the Attach API. It puts the client classes on a loader whose
// parent is the game's own class loader, so the usual Minecraft / Fabric API types resolve, then
// starts the client exactly like a mod initializer would.
public class Hook {
    private static URLClassLoader injected; // one copy per game JVM, a second run does nothing

    // called by the client on self destruct: drop the loader reference so the client classes can be
    // collected and the jar is not pinned open
    public static void detach() {
        injected = null;
    }

    public static void agentmain(String args, Instrumentation inst) {        try {
            if (FabricLoader.getInstance().isModLoaded(Text.s("bG9zdHNreQ=="))) {
                System.out.println(Text.s("W0xvc3RTa3ldIGFscmVhZHkgcnVubmluZyBmcm9tIHRoZSBtb2RzIGZvbGRlcg=="));
                return;
            }
            if (injected != null) {
                System.out.println(Text.s("W0xvc3RTa3ldIGFscmVhZHkgaW5qZWN0ZWQ="));
                return;
            }
            ClassLoader game = gameLoader(inst);
            if (game == null) throw new IllegalStateException(Text.s("bm8gTWluZWNyYWZ0IGNsYXNzZXMgaW4gdGhpcyBKVk0="));
            Path jar = Path.of(Hook.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (!Files.isRegularFile(jar)) throw new IllegalStateException(Text.s("YWdlbnQgamFyIG5vdCBmb3VuZA=="));
            URLClassLoader loader = new GameChildLoader(new URL[]{jar.toUri().toURL()}, game);
            Class<?> client = Class.forName(Text.s("ZGV2Lmxvc3Rza3kuY29yZS5Db3Jl"), true, loader);
            client.getMethod(Text.s("b25Jbml0aWFsaXplQ2xpZW50")).invoke(client.getDeclaredConstructor().newInstance());
            injected = loader;
            System.out.println(Text.s("W0xvc3RTa3ldIGluamVjdGVkLCBwcmVzcyBSaWdodCBTaGlmdCBpbiBnYW1l"));
        } catch (Throwable t) {
            System.out.println(Text.s("W0xvc3RTa3ldIGluamVjdGlvbiBmYWlsZWQ6IA==") + t);
            t.printStackTrace();
        }
    }

    // the running game's class loader, found through Minecraft itself (intermediary name in a
    // normal install, mojmap name in a dev environment)
    private static ClassLoader gameLoader(Instrumentation inst) {
        for (Class<?> c : inst.getAllLoadedClasses()) {
            String n = c.getName();
            if (n.equals(Text.s("bmV0Lm1pbmVjcmFmdC5jbGFzc18zMTA=")) || n.equals(Text.s("bmV0Lm1pbmVjcmFmdC5jbGllbnQuTWluZWNyYWZ0"))) {
                return c.getClassLoader();
            }
        }
        return null;
    }

    // our own classes are loaded here first (the game loader cannot see the agent jar), everything
    // else goes up to the game loader
    private static final class GameChildLoader extends URLClassLoader {
        GameChildLoader(URL[] urls, ClassLoader parent) {
            super(urls, parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c == null) {
                    if (name.startsWith(Text.s("ZGV2Lmxvc3Rza3kuY29yZS4="))) {
                        try {
                            c = findClass(name);
                        } catch (ClassNotFoundException ignored) {
                        }
                    }
                    if (c == null) c = super.loadClass(name, false);
                }
                if (resolve) resolveClass(c);
                return c;
            }
        }
    }
}
