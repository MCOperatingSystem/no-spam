package net.kinggregv.nospam;

//? if >=26.1 {
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;
//?} else {
/*import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;
*///?}

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//?} else {
/*import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
*///?}
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.kinggregv.nospam.core.Classifier;
import net.kinggregv.nospam.core.Kind;
import net.kinggregv.nospam.core.Profile;
import net.kinggregv.nospam.core.SpamFilter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class NoSpamClient implements ClientModInitializer {
	public static final String ID = "nospam";
	public static final Logger LOG = LoggerFactory.getLogger("No Spam");

	private record Hidden(Component message, SpamFilter.Reason reason) {}

	private static final int LOG_SIZE = 100;
	private static final Deque<Hidden> hidden = new ArrayDeque<>();

	/** Profile key of the server you're on: its address, "singleplayer", or null in the menus. */
	private static String serverKey;
	private static SpamFilter filter;
	private static Set<String> names = Set.of();
	private static int learnedSaved;
	private static boolean openScreen;
	/** Set while this mod prints into chat, so its own lines aren't filtered. */
	private static boolean printing;
	private static int ticks;

	@Override
	public void onInitializeClient() {
		Config.load();
		if (Boolean.getBoolean("nospam.smoketest")) SmokeTest.register();

		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> join(mc));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> leave());

		ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> {
			String type = params.chatType().unwrapKey().map(k -> k.identifier().toString()).orElse("minecraft:chat");
			Kind kind = Classifier.ofChatType(type, isMe(sender));
			// Chat without a sender ("disguised" chat: what many servers and proxies send instead of
			// system messages) can be anything, so it's read like a system message.
			if (sender == null && kind == Kind.PUBLIC_CHAT) kind = Classifier.ofText(message.getString(), ownName(), names);
			return allow(message, kind);
		});
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (overlay) return true; // action bar: hidden by the HUD setting instead
			return allow(message, Classifier.ofText(message.getString(), ownName(), names));
		});

		hide(VanillaHudElements.SCOREBOARD, p -> p.hideSidebar);
		hide(VanillaHudElements.BOSS_BAR, p -> p.hideBossBars);
		hide(VanillaHudElements.TITLE_AND_SUBTITLE, p -> p.hideTitles);
		hide(VanillaHudElements.OVERLAY_MESSAGE, p -> p.hideActionBar);

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"));
		KeyMapping mapping = new KeyMapping("key.nospam.settings", InputConstants.UNKNOWN.getValue(), category);
		//? if >=26.1 {
		KeyMapping key = KeyMappingHelper.registerKeyMapping(mapping);
		//?} else {
		/*KeyMapping key = KeyBindingHelper.registerKeyBinding(mapping);
		*///?}

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (key.consumeClick()) openScreen = true;
			if (openScreen) {
				openScreen = false;
				setScreen(mc, new NoSpamScreen(null));
			}
			if (++ticks % 20 == 0) refreshNames(mc);
			if (ticks % 200 == 0) saveLearned();
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
			literal("nospam")
				.executes(ctx -> {
					openScreen = true; // after the chat screen has closed
					return 1;
				})
				.then(literal("hidden").executes(ctx -> {
					printHidden(ctx.getSource()::sendFeedback);
					return 1;
				}))
				.then(literal("forget").executes(ctx -> {
					int n = forgetLearned();
					ctx.getSource().sendFeedback(Component.translatable("nospam.forgot", n));
					return 1;
				}))));
	}

	/** Lists the last 20 hidden messages, with why each was hidden. */
	public static void printHidden(Consumer<Component> out) {
		printing = true;
		try {
			if (hidden.isEmpty()) {
				out.accept(Component.translatable("nospam.hidden.none"));
				return;
			}
			List<Hidden> list = List.copyOf(hidden);
			int from = Math.max(0, list.size() - 20);
			out.accept(Component.translatable("nospam.hidden.title", list.size() - from, list.size()).withStyle(ChatFormatting.YELLOW));
			for (Hidden h : list.subList(from, list.size())) {
				out.accept(Component.literal("[" + h.reason().label + "] ").withStyle(ChatFormatting.DARK_GRAY)
					.append(h.message().copy().withStyle(ChatFormatting.GRAY)));
			}
		} finally {
			printing = false;
		}
	}

	/** Adds a line to your chat, past the filter. */
	public static void print(Minecraft mc, Component line) {
		if (mc.player == null) return;
		boolean was = printing;
		printing = true;
		try {
			//? if >=26.1 {
			mc.player.sendSystemMessage(line);
			//?} else {
			/*mc.player.displayClientMessage(line, false);
			*///?}
		} finally {
			printing = was;
		}
	}

	/** Wraps a vanilla HUD element so it draws nothing while the active profile hides it. */
	private static void hide(Identifier element, Predicate<Profile> hidden) {
		HudElementRegistry.replaceElement(element, original -> HudHider.wrap(original, () -> hidden.test(active())));
	}

	public static void setScreen(Minecraft mc, Screen screen) {
		//? if >=26.2 {
		mc.gui.setScreen(screen);
		//?} else {
		/*mc.setScreen(screen);
		*///?}
	}

	private static boolean allow(Component message, Kind kind) {
		if (printing) return true;
		Minecraft mc = Minecraft.getInstance();
		if (filter == null) join(mc);
		SpamFilter.Reason reason;
		try {
			reason = filter.check(active(), kind, message.getString(), ownName(), names, System.currentTimeMillis());
		} catch (RuntimeException e) {
			LOG.error("Filter failed, showing the message", e);
			return true;
		}
		if (reason == null) return true;
		hidden.addLast(new Hidden(message, reason));
		while (hidden.size() > LOG_SIZE) hidden.removeFirst();
		return false;
	}

	private static void join(Minecraft mc) {
		saveLearned();
		serverKey = serverKey(mc);
		filter = new SpamFilter(Config.learned(serverKey));
		learnedSaved = Config.learned(serverKey).size();
		hidden.clear();
		refreshNames(mc);
	}

	private static void leave() {
		saveLearned();
		serverKey = null;
		filter = null;
		names = Set.of();
	}

	private static void saveLearned() {
		if (filter == null) return;
		int n = Config.learned(serverKey).size();
		if (n != learnedSaved) {
			learnedSaved = n;
			Config.saveLearned();
		}
	}

	/** Forgets the repeating messages learned on this server. */
	public static int forgetLearned() {
		Set<String> learned = Config.learned(serverKey);
		int n = learned.size();
		learned.clear();
		learnedSaved = -1;
		filter = new SpamFilter(learned);
		Config.saveLearned();
		learnedSaved = 0;
		return n;
	}

	public static int learnedCount() {
		return Config.learned(serverKey).size();
	}

	private static void refreshNames(Minecraft mc) {
		if (mc.getConnection() == null) {
			names = Set.of();
			return;
		}
		Set<String> s = new HashSet<>();
		for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
			s.add(info.getProfile().name().toLowerCase(Locale.ROOT));
		}
		names = s;
	}

	private static boolean isMe(GameProfile sender) {
		Minecraft mc = Minecraft.getInstance();
		return sender != null && sender.id().equals(mc.getGameProfile().id());
	}

	private static String ownName() {
		return Minecraft.getInstance().getGameProfile().name();
	}

	public static String serverKey() {
		return serverKey;
	}

	/** "play.example.net" (port 25565 left out), "realms: NAME", "singleplayer", or null in the menus. */
	static String serverKey(Minecraft mc) {
		ServerData server = mc.getCurrentServer();
		if (server != null) {
			if (server.isRealm()) return "realms: " + server.name;
			String ip = server.ip.strip().toLowerCase(Locale.ROOT);
			if (ip.endsWith(":25565")) ip = ip.substring(0, ip.length() - 6);
			if (ip.endsWith(".")) ip = ip.substring(0, ip.length() - 1);
			return ip;
		}
		return mc.isLocalServer() ? "singleplayer" : null;
	}

	/** The settings in use right now. */
	public static Profile active() {
		return Config.active(serverKey);
	}
}
