package dev.lostsky.core;

import com.sun.tools.attach.VirtualMachine;
import com.sun.tools.attach.VirtualMachineDescriptor;
import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;

// Standalone entry point: run the same jar with "java -jar" (or double click) while Minecraft is
// open and it attaches to the game and injects the client. It can also still be dropped into the
// mods folder like a normal Fabric mod.
public class Launcher {
    public static void main(String[] args) {
        String pid = null;
        boolean cli = false;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals(Text.s("LS1waWQ=")) && i + 1 < args.length) pid = args[++i];
            else if (args[i].equals(Text.s("LS1jbGk="))) cli = true;
        }
        if (cli || GraphicsEnvironment.isHeadless()) {
            console(pid);
            return;
        }
        String target = pid;
        SwingUtilities.invokeLater(() -> new Picker(target).setVisible(true));
    }

    private static void console(String pid) {
        String result;
        try {
            if (pid == null) {
                List<VirtualMachineDescriptor> games = games();
                if (games.isEmpty()) throw new IllegalStateException(
                        Text.s("Tm8gcnVubmluZyBNaW5lY3JhZnQgZm91bmQuIFN0YXJ0IHRoZSBnYW1lIGZpcnN0LCB0aGVuIHJ1biB0aGlzIGphciBhZ2Fpbi4="));
                pid = games.get(0).id();
            }
            result = attach(pid);
        } catch (Throwable t) {
            result = Text.s("SW5qZWN0aW9uIGZhaWxlZDog") + t;
        }
        System.out.println(result);
    }

    // attach and load the agent. A freshly started game is not ready for attach right away, so the
    // attempt is repeated for a few seconds before giving up.
    static String attach(String pid) throws Exception {
        Path jar = jar();
        if (jar == null) throw new IllegalStateException(Text.s("dGhlIGphciBmaWxlIGNvdWxkIG5vdCBiZSBsb2NhdGVk"));
        Throwable last = null;
        for (int i = 0; i < 20; i++) {
            try {
                VirtualMachine vm = VirtualMachine.attach(pid);
                try {
                    vm.loadAgent(jar.toString(), Text.s(""));
                } finally {
                    vm.detach();
                }
                return Text.s("SW5qZWN0ZWQgaW50byBNaW5lY3JhZnQgKHBpZCA=") + pid + Text.s("KS4gUHJlc3MgUmlnaHQgU2hpZnQgaW4gZ2FtZS4=");
            } catch (Throwable t) {
                last = t;
                Thread.sleep(500);
            }
        }
        throw new Exception(last == null ? Text.s("YXR0YWNoIGZhaWxlZA==") : last.getMessage());
    }

    // running JVMs that look like Minecraft (Fabric starts through KnotClient, the launcher
    // process name usually contains "minecraft")
    static List<VirtualMachineDescriptor> games() {
        List<VirtualMachineDescriptor> out = new ArrayList<>();
        try {
            for (VirtualMachineDescriptor d : VirtualMachine.list()) {
                String n = d.displayName().toLowerCase();
                if (n.contains(Text.s("bWluZWNyYWZ0")) || n.contains(Text.s("a25vdA==")) || n.contains(Text.s("ZmFicmlj"))) out.add(d);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    // our own jar, so the agent can load the client classes from it
    static Path jar() {
        try {
            java.security.CodeSource src = Launcher.class.getProtectionDomain().getCodeSource();
            if (src != null) {
                Path p = Paths.get(src.getLocation().toURI());
                if (Files.isRegularFile(p) && p.getFileName().toString().endsWith(Text.s("Lmphcg=="))) return p;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
