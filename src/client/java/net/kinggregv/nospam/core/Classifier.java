package net.kinggregv.nospam.core;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tells player chat, direct messages and your own messages apart from server messages, for
 * messages a server sends as plain text (most big servers format chat themselves).
 * Signed chat is classified from its chat type instead, see {@link #ofChatType}.
 */
public final class Classifier {
	private Classifier() {}

	private static final String NAME = "([A-Za-z0-9_]{1,16})";
	/** Ranks, tags and symbols before a name: "[MVP+] ", "[Lv12] ", "(Team) ", "✦ ". */
	private static final String PREFIX = "((?:[\\[({][^\\])}]{0,32}[\\])}]\\s*|[^\\w\\s\\[({<]{1,3}\\s*)*)";
	/** Tags after a name, before the separator: " [Guild]". */
	private static final String SUFFIX = "(?:\\s*[\\[({][^\\])}]{0,32}[\\])}])*";

	private static final Pattern VANILLA = Pattern.compile("^" + PREFIX + "<" + PREFIX + NAME + SUFFIX + ">\\s");
	private static final Pattern CHAT = Pattern.compile("^" + PREFIX + NAME + SUFFIX + "\\s*(?::|»|>>|>|\\|)\\s");

	private static final Pattern DM_IN = Pattern.compile(
		"^(?:[\\[(]\\s*)?(?:from|message from|pm from|whisper from)\\s+" + PREFIX + NAME + "\\b"
			+ "|^" + PREFIX + NAME + "\\s+whispers(?: to you)?\\s*:"
			+ "|^[\\[(]\\s*" + PREFIX + NAME + "\\s*(?:->|→|➡|»|>>)\\s*(?:me|you)\\s*[\\])]",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern DM_OUT = Pattern.compile(
		"^(?:[\\[(]\\s*)?(?:to|message to|pm to|whisper to)\\s+" + PREFIX + NAME + "\\b\\s*[^:]{0,20}:"
			+ "|^you whisper to\\s"
			+ "|^[\\[(]\\s*(?:me|you)\\s*(?:->|→|➡|»|>>)",
		Pattern.CASE_INSENSITIVE);

	/**
	 * @param text  the message as plain text
	 * @param own   your player name
	 * @param names lower-case names of players in the tab list
	 */
	public static Kind ofText(String text, String own, Set<String> names) {
		String s = text.strip();
		int nl = s.indexOf('\n');
		if (nl >= 0) s = s.substring(0, nl).strip(); // a multi-line message is judged by its first line
		if (DM_OUT.matcher(s).find()) return Kind.OWN;
		if (DM_IN.matcher(s).find()) return Kind.DIRECT;

		Matcher m = VANILLA.matcher(s);
		if (m.find()) return own.equalsIgnoreCase(m.group(3)) ? Kind.OWN : Kind.PUBLIC_CHAT;

		m = CHAT.matcher(s);
		if (m.find()) {
			String name = m.group(2);
			if (own.equalsIgnoreCase(name)) return Kind.OWN;
			if (names.contains(name.toLowerCase(Locale.ROOT))) return Kind.PUBLIC_CHAT;
			// "[Rank] Someone: hi" from a player not in the tab list (other lobby, hidden tab list)
			if (!m.group(1).isBlank() && m.group(1).contains("[")) return Kind.PUBLIC_CHAT;
		}
		return Kind.SERVER;
	}

	/**
	 * For signed chat: the chat type's id ("minecraft:chat", "minecraft:msg_command_incoming", ...)
	 * and whether you sent it.
	 */
	public static Kind ofChatType(String type, boolean fromMe) {
		String path = type.substring(type.indexOf(':') + 1);
		if (path.endsWith("_outgoing")) return Kind.OWN;
		if (fromMe) return Kind.OWN;
		if (path.startsWith("msg_command") || path.startsWith("team_msg_command")) return Kind.DIRECT;
		return Kind.PUBLIC_CHAT;
	}

	/** Whether the text names you as a whole word. */
	public static boolean mentions(String text, String own) {
		if (own.isEmpty()) return false;
		return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(own) + "(?![A-Za-z0-9_])", Pattern.CASE_INSENSITIVE)
			.matcher(text).find();
	}
}
