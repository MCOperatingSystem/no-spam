package net.kinggregv.nospam;

import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;

/**
 * Automated in-game check, run with ./gradlew :VERSION:runClient -Psmoketest: on the title
 * screen it opens the settings screen, feeds messages through the chat events, and checks the
 * toast and HUD hooks, then prints "[nospam smoke test] OK" (or FAILED) and quits.
 */
final class SmokeTest {
	private SmokeTest() {}

	private static int ticks;

	static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			ticks++;
			if (ticks == 300) {
				System.out.println("[nospam smoke test] showing NoSpamScreen");
				NoSpamClient.setScreen(mc, new NoSpamScreen(screen(mc)));
			} else if (ticks == 360) {
				String problem;
				try {
					problem = run(mc);
				} catch (Throwable t) {
					t.printStackTrace();
					problem = t.toString();
				}
				System.out.println(problem == null ? "[nospam smoke test] OK" : "[nospam smoke test] FAILED: " + problem);
				System.out.flush();
				Runtime.getRuntime().halt(problem == null ? 0 : 1);
			}
		});
	}

	private static Screen screen(Minecraft mc) {
		//? if >=26.2 {
		return mc.gui.screen();
		//?} else {
		/*return mc.screen;
		*///?}
	}

	private static String run(Minecraft mc) throws Exception {
		if (!(screen(mc) instanceof NoSpamScreen s)) return "settings screen not open: " + screen(mc);
		s.onClose();

		if (FabricLoader.getInstance().isModLoaded("modmenu")) {
			var ours = FabricLoader.getInstance().getEntrypointContainers("modmenu", ModMenuApi.class).stream()
				.filter(c -> c.getProvider().getMetadata().getId().equals(NoSpamClient.ID)).toList();
			if (ours.size() != 1) return "Mod Menu entrypoint missing";
			if (!(ours.get(0).getEntrypoint().getModConfigScreenFactory().create(null) instanceof NoSpamScreen)) {
				return "Mod Menu button opens the wrong screen";
			}
			System.out.println("[nospam smoke test] Mod Menu button checked");
		}

		if (Arrays.stream(ToastManager.class.getDeclaredMethods()).noneMatch(m -> m.getName().contains("nospam$hide"))) {
			return "toast mixin not applied";
		}

		var game = ClientReceiveMessageEvents.ALLOW_GAME.invoker();
		if (!game.allowReceiveGameMessage(Component.literal("Welcome to the server!"), false)) return "welcome hidden";
		if (game.allowReceiveGameMessage(Component.literal("Searching for match..."), false)) return "search shown";
		if (game.allowReceiveGameMessage(Component.literal("3..."), false)) return "countdown shown";
		if (!game.allowReceiveGameMessage(Component.literal("<Steve> 3..."), false)) return "player chat hidden";
		if (!game.allowReceiveGameMessage(Component.literal("From Steve: hi"), false)) return "direct message hidden";
		if (!game.allowReceiveGameMessage(Component.literal("Match started!"), true)) return "action bar dropped from chat events";

		// HUD hiding: wrap a fake element and draw it with the sidebar hidden and shown
		int[] drawn = {0};
		HudElement fake = (HudElement) Proxy.newProxyInstance(HudElement.class.getClassLoader(), new Class<?>[] {HudElement.class},
			(proxy, m, args) -> {
				if (m.getReturnType() == void.class) drawn[0]++;
				return null;
			});
		boolean[] hide = {true};
		HudElement wrapped = HudHider.wrap(fake, () -> hide[0]);
		Method draw = Arrays.stream(HudElement.class.getMethods())
			.filter(m -> m.getName().equals("render") || m.getName().equals("extractRenderState")).findFirst().orElseThrow();
		Object[] none = new Object[draw.getParameterCount()];
		draw.invoke(wrapped, none);
		if (drawn[0] != 0) return "hidden HUD element was drawn";
		hide[0] = false;
		draw.invoke(wrapped, none);
		if (drawn[0] != 1) return "shown HUD element was not drawn";
		return null;
	}
}
