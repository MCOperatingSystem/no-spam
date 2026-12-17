package net.kinggregv.nospam.core;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Decides which chat lines to hide. Repeating server messages are learned: once a message
 * with the same shape (names, numbers and short values left out) has come
 * {@link #LEARN_AFTER} times, the following ones are hidden, and the shape is remembered for
 * that server.
 */
public final class SpamFilter {
	public static final int LEARN_AFTER = 3;
	/** The same line again within this time is hidden. */
	public static final long DUPLICATE_MS = 60_000;

	/** Messages every match-based server sends: queues, countdowns, start lines. */
	private static final Pattern BUILT_IN = Pattern.compile(String.join("|",
		"^[\\d]{1,2}\\s*(?:\\.{2,}|…|!|s|sec(?:ond)?s?)?$",
		"\\b(?:starting|starts|begins|beginning|start|teleporting|ends?|ending|closes?|closing)\\s+in\\s+#",
		"^(?:searching|looking)\\s+for\\s+(?:a\\s+)?(?:match|game|opponents?|players?|server)",
		"^(?:match|game|round|duel|fight)\\s+(?:started|starting|found|begins?|start)\\b",
		"^(?:you\\s+(?:have\\s+)?)?(?:joined|left)\\s+the\\s+queue",
		"^queue[ds]?\\b",
		"^(?:sending|connecting)\\s+(?:you\\s+)?to\\s+",
		"^(?:go|fight)!?$"), Pattern.CASE_INSENSITIVE);

	private static final Pattern NUMBER = Pattern.compile("[-+]?\\d+(?:[.,:]\\d+)*");
	/** "Map: Coral", "Ping: # ms", "• Opponent: @": a short label followed by up to 3 words. */
	private static final Pattern LABEL_VALUE = Pattern.compile("^[^a-z0-9@#]{0,3}[a-z][a-z ]{0,23}:\\s*\\S+(?:\\s\\S+){0,2}$");
	/** Lines of a block (a match info list) that arrive right after a hidden line are hidden with it. */
	public static final long BURST_MS = 1500;
	private static final Pattern SPACE = Pattern.compile("\\s+");

	public enum Reason {
		BLOCKED_WORD("blocked word"),
		PUBLIC_CHAT("public chat"),
		DUPLICATE("repeated"),
		PREDICTABLE("predictable"),
		LEARNED("repeats regularly");

		public final String label;

		Reason(String label) {
			this.label = label;
		}
	}

	private final Map<String, Integer> counts = new HashMap<>();
	private final Set<String> learned;
	private final Deque<Map.Entry<String, Long>> recent = new ArrayDeque<>();
	private long lastHidden = Long.MIN_VALUE / 2;

	/** @param learned shapes learned on this server before; added to as new ones are learned */
	public SpamFilter(Set<String> learned) {
		this.learned = learned;
	}

	/**
	 * @return why the line should be hidden, or null to show it
	 */
	public Reason check(Profile p, Kind kind, String text, String own, Set<String> names, long now) {
		// Several lines in one message (a whole match info block): hidden only if every line would be
		if (text.indexOf('\n') >= 0 && kind == Kind.SERVER) {
			Reason first = null;
			boolean shown = false;
			for (String line : text.split("\\R")) {
				if (line.isBlank()) continue;
				Reason r = checkLine(p, kind, line, own, names, now); // every line, so each is counted
				if (r == null) shown = true;
				else if (first == null) first = r;
			}
			return shown ? null : first;
		}
		return checkLine(p, kind, text, own, names, now);
	}

	private Reason checkLine(Profile p, Kind kind, String text, String own, Set<String> names, long now) {
		String flat = text.strip();
		if (flat.isEmpty()) return p.hideRepeating && now - lastHidden <= BURST_MS ? Reason.LEARNED : null;

		if (kind != Kind.OWN) {
			String lower = flat.toLowerCase(Locale.ROOT);
			for (String w : p.blockedWords) {
				if (lower.contains(w.toLowerCase(Locale.ROOT))) return Reason.BLOCKED_WORD;
			}
		}
		if (kind == Kind.OWN && p.keepOwnMessages) return null;
		if (kind == Kind.DIRECT && p.keepDirectMessages) return null;

		if (kind == Kind.PUBLIC_CHAT && p.hidePublicChat && !(p.keepMentions && Classifier.mentions(flat, own))) {
			return Reason.PUBLIC_CHAT;
		}
		if (!p.hideRepeating) return null;

		if (duplicate(flat, now)) return Reason.DUPLICATE;
		if (kind != Kind.SERVER) return null;

		Reason r = repeating(flat, own, names, now);
		if (r != null) lastHidden = now;
		return r;
	}

	private Reason repeating(String flat, String own, Set<String> names, long now) {
		String shape = shape(flat, own, names);
		if (BUILT_IN.matcher(shape).find() || BUILT_IN.matcher(flat).find()) return Reason.PREDICTABLE;
		if (learned.contains(shape)) return Reason.LEARNED;
		int n = counts.merge(shape, 1, Integer::sum);
		if (n >= LEARN_AFTER) {
			learned.add(shape);
			return Reason.LEARNED;
		}
		if (now - lastHidden <= BURST_MS && LABEL_VALUE.matcher(shape).matches()) return Reason.LEARNED;
		return null;
	}

	private boolean duplicate(String flat, long now) {
		for (Iterator<Map.Entry<String, Long>> it = recent.iterator(); it.hasNext(); ) {
			if (now - it.next().getValue() > DUPLICATE_MS) it.remove();
		}
		boolean seen = false;
		for (Map.Entry<String, Long> e : recent) {
			if (e.getKey().equals(flat)) {
				seen = true;
				break;
			}
		}
		recent.addLast(Map.entry(flat, now));
		while (recent.size() > 200) recent.removeFirst();
		return seen;
	}

	/** The message with names, numbers and short values replaced, so repeats look the same. */
	public static String shape(String text, String own, Set<String> names) {
		String s = text.strip().toLowerCase(Locale.ROOT);
		StringBuilder out = new StringBuilder();
		for (String word : s.split("(?<=[^a-z0-9_])|(?=[^a-z0-9_])")) {
			out.append(!word.isEmpty() && (word.equals(own.toLowerCase(Locale.ROOT)) || names.contains(word)) ? "@" : word);
		}
		s = NUMBER.matcher(out).replaceAll("#");
		return SPACE.matcher(s).replaceAll(" ").strip();
	}
}
