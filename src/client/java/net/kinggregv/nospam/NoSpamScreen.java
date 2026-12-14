package net.kinggregv.nospam;

import net.kinggregv.nospam.core.Profile;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Settings for the server you're on (or the defaults), opened with /nospam or the key. */
public final class NoSpamScreen extends Screen {
	private static final int W = 150;
	private static final int H = 20;
	private static final int ROW = 22;

	private final Screen parent;
	private EditBox words;

	public NoSpamScreen(Screen parent) {
		super(Component.translatable("nospam.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		String key = NoSpamClient.serverKey();
		Profile p = NoSpamClient.active();
		boolean own = key != null && Config.active(key) != Config.defaults();

		int left = width / 2 - W - 5;
		int right = width / 2 + 5;
		int y = Math.max(6, (height - (ROW * 11 + 12)) / 2);

		Component where = key == null
			? Component.translatable("nospam.where.defaults")
			: Component.translatable("nospam.where.server", key);
		Component heading = getTitle().copy().append(" - ").append(where);
		int headingWidth = font.width(heading);
		addRenderableWidget(new StringWidget((width - headingWidth) / 2, y, headingWidth, 12, heading, font));
		y += 14;

		if (key != null) {
			addRenderableWidget(CycleButton.onOffBuilder(own)
				.create(width / 2 - W - 5, y, W * 2 + 10, H, Component.translatable("nospam.own"), (b, v) -> {
					saveWords();
					Config.setUseOwn(key, v);
					rebuildWidgets();
				}));
			y += ROW;
		}

		Object[][] toggles = {
			{"hidePublicChat", (Function<Profile, Boolean>) q -> q.hidePublicChat, (BiConsumer<Profile, Boolean>) (q, v) -> q.hidePublicChat = v},
			{"keepMentions", (Function<Profile, Boolean>) q -> q.keepMentions, (BiConsumer<Profile, Boolean>) (q, v) -> q.keepMentions = v},
			{"keepOwnMessages", (Function<Profile, Boolean>) q -> q.keepOwnMessages, (BiConsumer<Profile, Boolean>) (q, v) -> q.keepOwnMessages = v},
			{"keepDirectMessages", (Function<Profile, Boolean>) q -> q.keepDirectMessages, (BiConsumer<Profile, Boolean>) (q, v) -> q.keepDirectMessages = v},
			{"hideRepeating", (Function<Profile, Boolean>) q -> q.hideRepeating, (BiConsumer<Profile, Boolean>) (q, v) -> q.hideRepeating = v},
			{"hideSidebar", (Function<Profile, Boolean>) q -> q.hideSidebar, (BiConsumer<Profile, Boolean>) (q, v) -> q.hideSidebar = v},
			{"hideBossBars", (Function<Profile, Boolean>) q -> q.hideBossBars, (BiConsumer<Profile, Boolean>) (q, v) -> q.hideBossBars = v},
			{"hideTitles", (Function<Profile, Boolean>) q -> q.hideTitles, (BiConsumer<Profile, Boolean>) (q, v) -> q.hideTitles = v},
			{"hideActionBar", (Function<Profile, Boolean>) q -> q.hideActionBar, (BiConsumer<Profile, Boolean>) (q, v) -> q.hideActionBar = v},
			{"hideTutorialHints", (Function<Profile, Boolean>) q -> q.hideTutorialHints, (BiConsumer<Profile, Boolean>) (q, v) -> q.hideTutorialHints = v},
			{"hideRecipePopups", (Function<Profile, Boolean>) q -> q.hideRecipePopups, (BiConsumer<Profile, Boolean>) (q, v) -> q.hideRecipePopups = v},
			{"hideAdvancementPopups", (Function<Profile, Boolean>) q -> q.hideAdvancementPopups, (BiConsumer<Profile, Boolean>) (q, v) -> q.hideAdvancementPopups = v},
		};
		for (int i = 0; i < toggles.length; i++) {
			@SuppressWarnings("unchecked") Function<Profile, Boolean> get = (Function<Profile, Boolean>) toggles[i][1];
			@SuppressWarnings("unchecked") BiConsumer<Profile, Boolean> set = (BiConsumer<Profile, Boolean>) toggles[i][2];
			addRenderableWidget(CycleButton.onOffBuilder(get.apply(p))
				.create(i % 2 == 0 ? left : right, y, W, H, Component.translatable("nospam.option." + toggles[i][0]), (b, v) -> {
					set.accept(p, v);
					Config.save();
				}));
			if (i % 2 == 1) y += ROW;
		}

		addRenderableWidget(new StringWidget(left, y + 2, W * 2 + 10, 10, Component.translatable("nospam.words"), font));
		y += 12;
		words = new EditBox(font, left, y, W * 2 + 10, H, Component.translatable("nospam.words"));
		words.setMaxLength(2000);
		words.setValue(String.join("; ", p.blockedWords));
		words.setHint(Component.translatable("nospam.words.hint"));
		addRenderableWidget(words);
		y += ROW + 4;

		int third = (W * 2 + 10 - 8) / 3;
		addRenderableWidget(Button.builder(Component.translatable("nospam.forget", NoSpamClient.learnedCount()), b -> {
			NoSpamClient.forgetLearned();
			b.setMessage(Component.translatable("nospam.forget", 0));
		}).bounds(left, y, third, H).build());
		addRenderableWidget(Button.builder(Component.translatable("nospam.showHidden"), b -> {
			onClose();
			var mc = minecraft;
			if (mc != null) NoSpamClient.printHidden(line -> NoSpamClient.print(mc, line));
		}).bounds(left + third + 4, y, third, H).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
			.bounds(left + (third + 4) * 2, y, W * 2 + 10 - (third + 4) * 2, H).build());
	}

	private void saveWords() {
		if (words == null) return;
		Profile p = NoSpamClient.active();
		p.blockedWords = new ArrayList<>(Arrays.stream(words.getValue().split(";"))
			.map(String::strip).filter(s -> !s.isEmpty()).distinct().toList());
		Config.save();
	}

	@Override
	public void removed() {
		saveWords();
		super.removed();
	}

	@Override
	public void onClose() {
		saveWords();
		words = null;
		if (minecraft != null) NoSpamClient.setScreen(minecraft, parent);
	}
}
