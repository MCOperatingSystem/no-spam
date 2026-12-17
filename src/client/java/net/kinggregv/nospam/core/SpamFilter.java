package net.kinggregv.nospam.core;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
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
	/** What a player said: the text after "Name: ". */
	private static final Pattern CHAT_BODY = Pattern.compile("^.{0,80}?(?::|»|>>|>)\\s+(.+)$");
	public static final long PILE_ON_MS = 20_000;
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

	private final Deque<Template> templates = new ArrayDeque<>();
	private final Deque<Map.Entry<String, Long>> bodies = new ArrayDeque<>();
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
		if (kind == Kind.PUBLIC_CHAT && pileOn(flat, now)) return Reason.DUPLICATE;
		if (kind != Kind.SERVER) return null;

		Reason r = repeating(flat, own, names, now);
		if (r != null) lastHidden = now;
		return r;
	}

	private Reason repeating(String flat, String own, Set<String> names, long now) {
		String shape = shape(flat, own, names);
		if (BUILT_IN.matcher(shape).find() || BUILT_IN.matcher(flat).find()) return Reason.PREDICTABLE;
		if (learned.contains(shape)) return Reason.LEARNED;
		String[] tokens = shape.split(" ");
		for (String t : learned) {
			if (t.indexOf('*') >= 0 && matches(t.split(" "), tokens)) return Reason.LEARNED;
		}

		// Count it against a similar earlier message, so "✘ Alice was banned for X" and
		// "✘ Bob was banned for X" count as the same message once they've generalized to "✘ * was banned for X"
		Template seen = null;
		for (Template t : templates) {
			String[] merged = t.merge(tokens);
			if (merged != null) {
				t.tokens = merged;
				seen = t;
				break;
			}
		}
		if (seen == null) {
			seen = new Template(tokens);
			templates.addLast(seen);
			while (templates.size() > 300) templates.removeFirst();
		}
		if (++seen.count >= LEARN_AFTER) {
			learned.add(String.join(" ", seen.tokens));
			return Reason.LEARNED;
		}
		if (now - lastHidden <= BURST_MS && LABEL_VALUE.matcher(shape).matches()) return Reason.LEARNED;
		return null;
	}

	/** A learned shape with "*" for words that change; a trailing "**" also allows any ending. */
	static boolean matches(String[] template, String[] tokens) {
		boolean open = template.length > 0 && template[template.length - 1].equals("**");
		int fixed = open ? template.length - 1 : template.length;
		if (open ? tokens.length < fixed : tokens.length != fixed) return false;
		for (int i = 0; i < fixed; i++) {
			if (!template[i].equals("*") && !template[i].equals(tokens[i])) return false;
		}
		return true;
	}

	/** Messages seen but not learned yet, with the words that differed between them replaced by "*". */
	private static final class Template {
		String[] tokens;
		int count;

		Template(String[] tokens) {
			this.tokens = tokens;
		}

		/** This template widened to cover the message, or null if they're too different. */
		String[] merge(String[] other) {
			if (matches(tokens, other)) return tokens;
			boolean open = tokens[tokens.length - 1].equals("**");
			if (!open && tokens.length == other.length) {
				// same length: at most a quarter of the words differ (at least one), at least 2 the same
				int diff = 0;
				for (int i = 0; i < tokens.length; i++) if (!tokens[i].equals("*") && !tokens[i].equals(other[i])) diff++;
				int same = tokens.length - diff;
				if (diff <= Math.max(1, tokens.length / 4) && same >= 2) {
					String[] out = tokens.clone();
					for (int i = 0; i < out.length; i++) if (!out[i].equals(other[i])) out[i] = "*";
					return out;
				}
			}
			// different endings: the first 5 words match (1 may differ), both at least 6 words long
			int fixed = open ? tokens.length - 1 : tokens.length;
			if (fixed >= 5 && other.length >= 6 && (open || tokens.length >= 6)) {
				int diff = 0;
				for (int i = 0; i < 5; i++) if (!tokens[i].equals("*") && !tokens[i].equals(other[i])) diff++;
				if (diff <= 1) {
					String[] out = new String[6];
					for (int i = 0; i < 5; i++) out[i] = tokens[i].equals(other[i]) ? tokens[i] : "*";
					out[5] = "**";
					return out;
				}
			}
			return null;
		}
	}

	/** Short chat lines lots of players send at once ("gg" after a match): only the first two show. */
	private boolean pileOn(String flat, long now) {
		Matcher m = CHAT_BODY.matcher(flat);
		if (!m.find()) return false;
		String body = m.group(1).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
		if (body.isEmpty() || body.length() > 12) return false;
		while (!bodies.isEmpty() && now - bodies.peekFirst().getValue() > PILE_ON_MS) bodies.removeFirst();
		int n = 0;
		for (Map.Entry<String, Long> e : bodies) if (e.getKey().equals(body)) n++;
		bodies.addLast(Map.entry(body, now));
		return n >= 2;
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
