package net.kinggregv.nospam;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.function.BooleanSupplier;

/**
 * Wraps a HUD element so its drawing is skipped while hidden. A proxy, because the element's
 * drawing method has a different name and arguments in each Minecraft version.
 */
final class HudHider {
	private HudHider() {}

	static HudElement wrap(HudElement original, BooleanSupplier hidden) {
		InvocationHandler handler = (proxy, method, args) -> {
			if (method.getDeclaringClass() == Object.class) {
				return switch (method.getName()) {
					case "equals" -> proxy == args[0];
					case "hashCode" -> System.identityHashCode(proxy);
					default -> "NoSpam[" + original + "]";
				};
			}
			if (method.getReturnType() == void.class
				&& (method.getName().equals("render") || method.getName().equals("extractRenderState"))
				&& hidden.getAsBoolean()) {
				return null;
			}
			try {
				return method.invoke(original, args);
			} catch (InvocationTargetException e) {
				throw e.getCause();
			}
		};
		return (HudElement) Proxy.newProxyInstance(HudElement.class.getClassLoader(), new Class<?>[] {HudElement.class}, handler);
	}
}
