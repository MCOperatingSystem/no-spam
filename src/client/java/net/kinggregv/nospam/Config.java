package net.kinggregv.nospam;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.kinggregv.nospam.core.Profile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * config/no-spam.json: the default profile and each server's own one (by address).
 * config/no-spam-learned.json: per server, the shapes of messages learned as repeating.
 */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("no-spam.json");
	private static final Path LEARNED_FILE = FabricLoader.getInstance().getConfigDir().resolve("no-spam-learned.json");

	private static final class Data {
		Profile defaults = new Profile();
		Map<String, Profile> servers = new TreeMap<>();
	}

	private static Data data = new Data();
	private static Map<String, Set<String>> learned = new HashMap<>();

	private Config() {}

	public static void load() {
		try {
			if (Files.exists(FILE)) {
				Data d = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), Data.class);
				if (d != null) data = d;
			}
		} catch (Exception e) {
			NoSpamClient.LOG.warn("Couldn't read {}, using defaults", FILE, e);
		}
		if (data.defaults == null) data.defaults = new Profile();
		if (data.servers == null) data.servers = new TreeMap<>();
		data.defaults.fix();
		data.servers.values().removeIf(p -> p == null);
		data.servers.values().forEach(Profile::fix);

		try {
			if (Files.exists(LEARNED_FILE)) {
				Map<String, Set<String>> l = GSON.fromJson(Files.readString(LEARNED_FILE, StandardCharsets.UTF_8),
					new TypeToken<Map<String, LinkedHashSet<String>>>() {}.getType());
				if (l != null) learned = new HashMap<>(l);
			}
		} catch (Exception e) {
			NoSpamClient.LOG.warn("Couldn't read {}", LEARNED_FILE, e);
		}
		learned.values().removeIf(s -> s == null);
	}

	public static void save() {
		write(FILE, GSON.toJson(data));
	}

	public static void saveLearned() {
		write(LEARNED_FILE, GSON.toJson(new TreeMap<>(learned)));
	}

	private static void write(Path file, String json) {
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, json, StandardCharsets.UTF_8);
			Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			NoSpamClient.LOG.warn("Couldn't save {}", file, e);
		}
	}

	public static Profile defaults() {
		return data.defaults;
	}

	/** The server's own profile, or null if it never had one. */
	public static Profile server(String key) {
		return key == null ? null : data.servers.get(key);
	}

	/** The settings in use on that server. */
	public static Profile active(String key) {
		Profile p = server(key);
		return p != null && p.useOwn ? p : data.defaults;
	}

	/** Gives the server its own settings (a copy of the defaults the first time) or goes back to the defaults. */
	public static void setUseOwn(String key, boolean own) {
		Profile p = data.servers.get(key);
		if (p == null) {
			if (!own) return;
			p = data.defaults.copy();
			data.servers.put(key, p);
		}
		p.useOwn = own;
		save();
	}

	public static Set<String> learned(String key) {
		return learned.computeIfAbsent(key == null ? "" : key, k -> new LinkedHashSet<>());
	}
}
