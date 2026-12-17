/** Checks the chat filter without Minecraft (run by the "filter tests" CI step). */
import net.kinggregv.nospam.core.*;
import java.util.*;

public class FilterTest {
	static int fails = 0;
	static void eq(Object want, Object got, String what) {
		if (!Objects.equals(want, got)) { fails++; System.out.println("FAIL " + what + ": want " + want + " got " + got); }
	}
	public static void main(String[] a) {
		Set<String> names = Set.of("rip__1", "steve", "alex", "notch");
		String me = "Kinggregv2";
		// classifier
		eq(Kind.PUBLIC_CHAT, Classifier.ofText("<Steve> hello", me, names), "vanilla");
		eq(Kind.OWN, Classifier.ofText("<Kinggregv2> hello", me, names), "vanilla own");
		eq(Kind.PUBLIC_CHAT, Classifier.ofText("[MVP+] Steve: hi", me, names), "rank chat");
		eq(Kind.PUBLIC_CHAT, Classifier.ofText("[VIP] Unknown_Guy: hi", me, names), "rank unknown");
		eq(Kind.PUBLIC_CHAT, Classifier.ofText("Steve » gg", me, names), "arrow chat");
		eq(Kind.PUBLIC_CHAT, Classifier.ofText("[Lv12] [Guild] Alex [Pro]: yo", me, names), "multi tag");
		eq(Kind.OWN, Classifier.ofText("[MVP] Kinggregv2: hi", me, names), "own rank");
		eq(Kind.SERVER, Classifier.ofText("Map: Coral", me, names), "map");
		eq(Kind.SERVER, Classifier.ofText("• Opponent: Rip__1", me, names), "opponent");
		eq(Kind.SERVER, Classifier.ofText("Searching for match...", me, names), "search");
		eq(Kind.SERVER, Classifier.ofText("Welcome to the server!", me, names), "welcome");
		eq(Kind.DIRECT, Classifier.ofText("From [MVP+] Steve: psst", me, names), "dm from");
		eq(Kind.OWN, Classifier.ofText("To Steve: psst", me, names), "dm to");
		eq(Kind.DIRECT, Classifier.ofText("Steve whispers to you: psst", me, names), "whisper");
		eq(Kind.OWN, Classifier.ofText("You whisper to Steve: psst", me, names), "whisper out");
		eq(Kind.DIRECT, Classifier.ofText("[Steve -> me] psst", me, names), "essentials in");
		eq(Kind.OWN, Classifier.ofText("[me -> Steve] psst", me, names), "essentials out");
		eq(Kind.SERVER, Classifier.ofText("Total: 5 coins", me, names), "total coins");
		eq(Kind.DIRECT, Classifier.ofChatType("minecraft:msg_command_incoming", false), "type in");
		eq(Kind.OWN, Classifier.ofChatType("minecraft:msg_command_outgoing", false), "type out");
		eq(Kind.PUBLIC_CHAT, Classifier.ofChatType("minecraft:chat", false), "type chat");
		eq(Kind.OWN, Classifier.ofChatType("minecraft:chat", true), "type chat me");
		eq(true, Classifier.mentions("hey kinggregv2 come", me), "mention");
		eq(false, Classifier.mentions("hey kinggregv22 come", me), "no mention");

		// the screenshot, three matches in a row
		Profile p = new Profile();
		SpamFilter f = new SpamFilter(new HashSet<>());
		String[] block = {"Casual Cart", "• Ping Range: [Unrestricted]", "Searching for match...", "",
			"Casual Match", "• Map: %MAP%", "• Opponent: %OPP%", "• Ping: %PING% ms", "",
			"5...", "4...", "3...", "2...", "1...", "Match started!"};
		String[] maps = {"Coral", "Desert", "Forest", "Snow"};
		String[] opps = {"Rip__1", "Steve", "Alex", "Notch"};
		long t = 0;
		for (int round = 0; round < 4; round++) {
			List<String> shown = new ArrayList<>();
			for (String line : block) {
				String l = line.replace("%MAP%", maps[round]).replace("%OPP%", opps[round]).replace("%PING%", String.valueOf(90 + round * 7));
				Kind k = Classifier.ofText(l, me, names);
				var r = f.check(p, k, l, me, names, t);
				if (r == null) shown.add(l);
				t += 100;
			}
			System.out.println("round " + round + " shown: " + shown);
			t += 5 * 60_000;
		}
		// chat must survive
		t += 10_000;
		eq(null, f.check(p, Kind.PUBLIC_CHAT, "<Steve> gg", me, names, t), "chat gg");
		eq(null, f.check(p, Kind.PUBLIC_CHAT, "<Alex> gg", me, names, t + 1), "chat gg other");
		eq(SpamFilter.Reason.DUPLICATE, f.check(p, Kind.PUBLIC_CHAT, "<Steve> gg", me, names, t + 2), "chat dup");
		eq(null, f.check(p, Kind.PUBLIC_CHAT, "<Steve> gg", me, names, t + 70_000), "chat dup later");
		eq(null, f.check(p, Kind.OWN, "<Kinggregv2> 5...", me, names, t), "own countdown");
		eq(null, f.check(p, Kind.PUBLIC_CHAT, "<Steve> 5...", me, names, t), "chat countdown");
		// players' one-word chat as server text, repeated, must not be learned as a block label
		// public chat hidden
		Profile big = new Profile(); big.hidePublicChat = true;
		SpamFilter g = new SpamFilter(new HashSet<>());
		eq(SpamFilter.Reason.PUBLIC_CHAT, g.check(big, Kind.PUBLIC_CHAT, "[VIP] Steve: buy my stuff", me, names, 0), "big chat");
		eq(null, g.check(big, Kind.PUBLIC_CHAT, "[VIP] Steve: hey Kinggregv2", me, names, 0), "big mention");
		eq(null, g.check(big, Kind.DIRECT, "From Steve: hi", me, names, 0), "big dm");
		eq(null, g.check(big, Kind.OWN, "[VIP] Kinggregv2: hi", me, names, 0), "big own");
		big.blockedWords.add("discord.gg");
		eq(SpamFilter.Reason.BLOCKED_WORD, g.check(big, Kind.SERVER, "Join our DISCORD.GG/abc", me, names, 0), "blocked");
		Profile off = new Profile(); off.hideRepeating = false;
		SpamFilter h = new SpamFilter(new HashSet<>());
		for (int i = 0; i < 5; i++) eq(null, h.check(off, Kind.SERVER, "5...", me, names, i * 100_000L), "off " + i);
		// important server messages that come once or twice stay
		SpamFilter k = new SpamFilter(new HashSet<>());
		eq(null, k.check(p, Kind.SERVER, "You died! Respawn in the lobby.", me, names, 0), "died");
		eq(null, k.check(p, Kind.SERVER, "Note: you must verify your account first", me, names, 100), "note");
		// the same match info sent as one multi-line message per match (and as sender-less chat)
		SpamFilter m = new SpamFilter(new HashSet<>());
		List<Boolean> shownBlocks = new ArrayList<>();
		for (int round = 0; round < 4; round++) {
			String msg = "Casual Match\n\u2022 Map: " + maps[round] + "\n\u2022 Opponent: " + opps[round] + "\n\u2022 Ping: " + (90 + round) + " ms";
			Kind mk = Classifier.ofText(msg, me, names);
			eq(Kind.SERVER, mk, "multi-line kind");
			shownBlocks.add(m.check(p, mk, msg, me, names, round * 300_000L) == null);
		}
		eq(List.of(true, true, false, false), shownBlocks, "multi-line block learned");
		eq(SpamFilter.Reason.PREDICTABLE, m.check(p, Classifier.ofText("5...\n4...", me, names), "5...\n4...", me, names, 2_000_000L), "multi countdown");
		eq(null, m.check(p, Kind.SERVER, "Match started!\nYou are on team Red, defend the flag", me, names, 3_000_000L), "multi mixed");
		eq(Kind.PUBLIC_CHAT, Classifier.ofText("<Steve> hi\nsecond line", me, names), "multi-line chat");

		// Minemen Club log (Dec 17): tab list doesn't hold the chatters, chat has icons and rank words
		Set<String> none = Set.of();
		eq(Kind.PUBLIC_CHAT, Classifier.ofText("[item/diamond_sword@items] LT3 [\u2737] cezoh: i mean it", me, none), "mm icon rank");
		eq(Kind.PUBLIC_CHAT, Classifier.ofText("[item/diamond_sword@items] LT3 Crowus: .a", me, none), "mm icon rank 2");
		for (String l : new String[] {"NaPoLeOn_alex: hahah", "Doktarion34YT: nah", "_Zayro_: x", "DigitalSlime: ggs",
				"tictacthethird: Who Want To Learn Spear Mace or Sword /msg me", "Benny204: w pftq", "h8you_: gg", "boundar1ez: gg"}) {
			eq(Kind.PUBLIC_CHAT, Classifier.ofText(l, me, none), "mm chat " + l);
		}
		for (String l : new String[] {"\u25cf Host: erolshv", "\u25cf Players: 22", "Map: Coral", "Total: 5 coins", "\u2022 Ping: 101 ms",
				"\n\u2718 FiBropl was banned by AntiGamingChair for Unfair Advantage.\n", "\n\nTournament\n \u25cf Host: erolshv\n (CLICK TO JOIN)"}) {
			eq(Kind.SERVER, Classifier.ofText(l, me, none), "mm server " + l);
		}
		Profile hide = new Profile(); hide.hidePublicChat = true;
		SpamFilter mm = new SpamFilter(new HashSet<>());
		eq(SpamFilter.Reason.PUBLIC_CHAT, mm.check(hide, Classifier.ofText("NaPoLeOn_alex: hahah", me, none), "NaPoLeOn_alex: hahah", me, none, 0), "mm hidden");
		// ban broadcasts with different players: learned from the 3rd
		String[] banned = {"FiBropl", "xX_Pro_Xx", "Hacker99", "SomeGuy", "zed"};
		List<Boolean> bans = new ArrayList<>();
		for (int i = 0; i < banned.length; i++) {
			String b = "\n\u2718 " + banned[i] + " was banned by AntiGamingChair for Unfair Advantage.\n";
			bans.add(mm.check(p, Classifier.ofText(b, me, none), b, me, none, 100_000L * i) == null);
		}
		eq(List.of(true, true, false, false, false), bans, "ban broadcasts");
		String odd = "\u2718 Other was banned by AntiGamingChair for Killaura.";
		eq(SpamFilter.Reason.LEARNED, mm.check(p, Kind.SERVER, odd, me, none, 900_000L), "ban other reason");
		// tournament adverts with different hosts and modes
		List<Boolean> tours = new ArrayList<>();
		String[][] tt = {{"erolshv", "Bed Fight (3v3)", "22"}, {"Steve_1", "Sumo (1v1)", "8"}, {"abc", "Boxing (2v2)", "15"}, {"qwe", "Bridge (4v4)", "30"}};
		for (int i = 0; i < tt.length; i++) {
			String msg = "\n\nTournament\n \u25cf Host: " + tt[i][0] + "\n \u25cf Mode: " + tt[i][1] + "\n \u25cf Players: " + tt[i][2] + "\n \u25cf Status: Waiting\n (CLICK TO JOIN)\n\n";
			tours.add(mm.check(p, Classifier.ofText(msg, me, none), msg, me, none, 2_000_000L + 200_000L * i) == null);
		}
		eq(List.of(true, true, false, false), tours, "tournaments");
		// a wave of gg: first two show
		List<Boolean> ggs = new ArrayList<>();
		String[] who = {"Harac_Blockpest", "Introva", "Nx1_", "h8you_", "Mplayer4884", "boundar1ez"};
		for (int i = 0; i < who.length; i++) {
			String l = who[i] + ": gg";
			ggs.add(mm.check(p, Kind.PUBLIC_CHAT, l, me, none, 5_000_000L + 500L * i) == null);
		}
		eq(List.of(true, true, false, false, false, false), ggs, "gg wave");
		eq(null, mm.check(p, Kind.PUBLIC_CHAT, "Introva: gg", me, none, 5_100_000L), "gg later");
		eq(null, mm.check(p, Kind.PUBLIC_CHAT, "Doktarion34YT: i am not moling", me, none, 5_000_100L), "normal chat");
		// different server messages that only share a few words stay apart
		SpamFilter d = new SpamFilter(new HashSet<>());
		eq(null, d.check(p, Kind.SERVER, "You joined the red team", me, none, 0), "diff 1");
		eq(null, d.check(p, Kind.SERVER, "You won the game, well played", me, none, 1), "diff 2");
		eq(null, d.check(p, Kind.SERVER, "Your stats were saved to your profile", me, none, 2), "diff 3");

		System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
	}
}
