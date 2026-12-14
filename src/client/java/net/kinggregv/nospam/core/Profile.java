package net.kinggregv.nospam.core;

import java.util.ArrayList;
import java.util.List;

/** One set of settings: the default one, or a server's own. Field names are the JSON keys. */
public final class Profile {
	/** For a server profile: use these settings instead of the default ones. */
	public boolean useOwn = true;

	public boolean hidePublicChat = false;
	public boolean keepMentions = true;
	public boolean keepOwnMessages = true;
	public boolean keepDirectMessages = true;
	public boolean hideRepeating = true;

	public boolean hideSidebar = false;
	public boolean hideBossBars = false;
	public boolean hideTitles = false;
	public boolean hideActionBar = false;

	public boolean hideTutorialHints = true;
	public boolean hideRecipePopups = true;
	public boolean hideAdvancementPopups = false;

	/** Messages containing any of these (ignoring case) are always hidden. */
	public List<String> blockedWords = new ArrayList<>();

	public Profile copy() {
		Profile p = new Profile();
		p.useOwn = useOwn;
		p.hidePublicChat = hidePublicChat;
		p.keepMentions = keepMentions;
		p.keepOwnMessages = keepOwnMessages;
		p.keepDirectMessages = keepDirectMessages;
		p.hideRepeating = hideRepeating;
		p.hideSidebar = hideSidebar;
		p.hideBossBars = hideBossBars;
		p.hideTitles = hideTitles;
		p.hideActionBar = hideActionBar;
		p.hideTutorialHints = hideTutorialHints;
		p.hideRecipePopups = hideRecipePopups;
		p.hideAdvancementPopups = hideAdvancementPopups;
		p.blockedWords = new ArrayList<>(blockedWords);
		return p;
	}

	/** After loading JSON written by an older version, missing lists come back null. */
	public void fix() {
		if (blockedWords == null) blockedWords = new ArrayList<>();
		blockedWords.removeIf(w -> w == null || w.isBlank());
	}
}
