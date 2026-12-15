package net.kinggregv.nospam.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.kinggregv.nospam.NoSpamScreen;

/** The settings button for No Spam in Mod Menu's mod list. Only loaded when Mod Menu is installed. */
public final class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return NoSpamScreen::new;
	}
}
