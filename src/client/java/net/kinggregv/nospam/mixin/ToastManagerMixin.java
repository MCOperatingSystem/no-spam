package net.kinggregv.nospam.mixin;

import net.kinggregv.nospam.NoSpamClient;
import net.kinggregv.nospam.core.Profile;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drops tutorial hints ("Craft wooden planks"), recipe and advancement popups when the profile hides them. */
@Mixin(ToastManager.class)
public abstract class ToastManagerMixin {
	@Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
	private void nospam$hide(Toast toast, CallbackInfo ci) {
		Profile p = NoSpamClient.active();
		if ((toast instanceof TutorialToast && p.hideTutorialHints)
			|| (toast instanceof RecipeToast && p.hideRecipePopups)
			|| (toast instanceof AdvancementToast && p.hideAdvancementPopups)) {
			ci.cancel();
		}
	}
}
