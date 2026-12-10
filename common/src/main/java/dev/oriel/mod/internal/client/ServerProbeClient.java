package dev.oriel.mod.internal.client;

import dev.oriel.mod.client.OrielScreen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.oriel.mod.internal.Constants;
import dev.oriel.mod.internal.net.ClosedPayload;
import dev.oriel.mod.internal.net.DataPayload;
import dev.oriel.mod.internal.net.MessagePayload;
import dev.oriel.mod.internal.net.OpenPayload;
import dev.oriel.mod.internal.server.ServerProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Nonvisual network test driver. Uses existing pages; never changes their DOM or styles. */
public final class ServerProbeClient {
    public static final boolean ENABLED = !System.getProperty("oriel.probeRole", "").isEmpty();
    private static final boolean OWNER = System.getProperty("oriel.probeRole", "").equals("A");
    private static final long START = System.nanoTime();
    private static int opens, session = -1, attack = -1, delay, stopAfter = -1;
    private static boolean sent, checked;
    //? if >=26.4 {
    /*private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> completion;
    private static boolean connecting;
    *///?}

    private ServerProbeClient() {}

    public static void received(CustomPacketPayload payload) {
        if (payload instanceof OpenPayload p) {
            opens++;
            session = p.session();
        }
        if (payload instanceof DataPayload p && p.session() == ServerProbe.CONTROL) {
            JsonObject data = JsonParser.parseString(p.data()).getAsJsonObject();
            if (data.has("targetSession")) attack = data.get("targetSession").getAsInt();
            if (data.has("done")) {
                boolean okay = OWNER ? opens == 1 && sent : opens == 0 && checked && !(McClient.screen() instanceof OrielScreen);
                Constants.LOG.info("ORIEL_CLIENT_PROBE {} role={} opens={}", okay ? "PASS" : "FAIL", OWNER ? "A" : "B", opens);
                stopAfter = 10;
            }
        }
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if ((System.getProperty("oriel.probeProtocol") != null || Boolean.getBoolean("oriel.probeMissing"))
                && (McClient.screen() instanceof net.minecraft.client.gui.screens.DisconnectedScreen
                || McClient.screen() != null && McClient.screen().getClass().getName().equals(
                        "net.neoforged.neoforge.client.gui.ModMismatchDisconnectedScreen"))) {
            Constants.LOG.info("ORIEL_CLIENT_PROBE PASS {} disconnected", Boolean.getBoolean("oriel.probeMissing") ? "missing client" : "mismatched protocol");
            mc.stop();
            return;
        }
        if (stopAfter >= 0 && stopAfter-- == 0) { mc.stop(); return; }
        if (System.nanoTime() - START > 180_000_000_000L) {
            Constants.LOG.error("ORIEL_CLIENT_PROBE FAIL timeout");
            mc.stop();
            return;
        }
        //? if >=26.4 {
        /*if (System.getProperty("oriel.probeRole").equals("Command")) {
            if (mc.player == null) {
                var screen = McClient.screen();
                if (!connecting && !McClient.loadingOverlay() && (screen instanceof net.minecraft.client.gui.screens.TitleScreen
                        || screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen)) {
                    connecting = true;
                    mc.options.onboardingAccessibilityFinished();
                    String address = System.getProperty("oriel.probeAddress", "127.0.0.1:25565");
                    var server = new net.minecraft.client.multiplayer.ServerData("Oriel Command Probe", address,
                            net.minecraft.client.multiplayer.ServerData.Type.OTHER);
                    net.minecraft.client.gui.screens.ConnectScreen.startConnecting(screen, mc,
                            net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(address), server, false, null);
                } else if (screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen) {
                    Constants.LOG.error("ORIEL_COMMAND_PROBE FAIL disconnected before the command tree arrived");
                    mc.stop();
                }
                return;
            }
            var connection = mc.player.connection;
            var tree = connection.commandSuggestions();
            if (tree == net.minecraft.commands.SuggestionBox.EMPTY || sent) return;
            if (completion == null) completion = tree.parse("oriel o", connection.getSuggestionsProvider()).computeSuggestions();
            if (!completion.isDone()) return;
            boolean open = completion.join().getList().stream().anyMatch(s -> s.getText().equals("open"));
            boolean url = tree.parse("oriel open oriel:ui/about.html", connection.getSuggestionsProvider())
                    .parseResults().getContext().getNodes().size() == 3;
            if (open && url) {
                connection.sendCommand("oriel version");
                Constants.LOG.info("ORIEL_COMMAND_PROBE PASS joined server, completed /oriel o and parsed /oriel open URL");
            } else Constants.LOG.error("ORIEL_COMMAND_PROBE FAIL openCompletion={} urlParse={}", open, url);
            sent = true;
            stopAfter = 30;
            return;
        }
        *///?}
        if (mc.player == null) return;
        if (OWNER && session >= 0 && !sent && McClient.screen() instanceof OrielScreen screen
                && screen.driver().document() != null && ++delay > 40) {
            OrielClient.sendToServer(new MessagePayload(session, "probe-reply", new JsonPrimitive("owner-only").toString()));
            sent = true;
        }
        if (!OWNER && attack >= 0 && !checked) {
            OrielClient.sendToServer(new MessagePayload(attack, "probe-reply", new JsonPrimitive("owner-only").toString()));
            OrielClient.sendToServer(new ClosedPayload(attack));
            if (opens != 0 || McClient.screen() instanceof OrielScreen) {
                Constants.LOG.error("ORIEL_CLIENT_PROBE FAIL observer got a page");
                mc.stop();
                return;
            }
            mc.player.connection.sendCommand("oriel-probe observer-ok");
            checked = true;
        }
    }
}
