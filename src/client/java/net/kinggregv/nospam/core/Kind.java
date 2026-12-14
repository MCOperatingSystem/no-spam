package net.kinggregv.nospam.core;

/** What a chat line is, as far as the filter can tell. */
public enum Kind {
	/** Something you said (or a direct message you sent). */
	OWN,
	/** A direct (private) or team message to you. */
	DIRECT,
	/** Another player talking in public chat. */
	PUBLIC_CHAT,
	/** Anything else the server sends: announcements, game messages, queues, countdowns. */
	SERVER
}
