package me.itemstacker;

import java.util.Locale;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

import com.github.retrooper.packetevents.PacketEvents;

import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import me.itemstacker.commands.ItemStackerCommand;
import me.itemstacker.listeners.GeneralListeners;
import me.itemstacker.managers.ConfigManager;
import me.itemstacker.managers.Manager;
import me.itemstacker.utils.Channels;
import me.itemstacker.utils.Platform;
import me.itemstacker.utils.Store;
import me.itemstacker.utils.Visuals;

public class Core extends JavaPlugin {

	private static Core instance;
	private ConfigManager configManager;
	private Manager manager;
	private boolean packets;

	public static Core getInstance() {
		return instance;
	}

	public ConfigManager getConfigManager() {
		return configManager;
	}

	public Manager getManager() {
		return manager;
	}

	public String getTag() {
		return configManager.tag;
	}

	@Override
	public void onLoad() {
		instance = this;
		// loaded with players online: a previous instance that failed halfway may have left its handlers behind
		dropHandlers();
		bootPackets();
	}

	private void dropHandlers() {
		int dropped = Channels.drop("pe-", "-" + getName().toLowerCase(Locale.ROOT));
		if (dropped > 0) getLogger().info("Removed " + dropped + " network handler(s) left by a previous instance");
	}

	/**
	 * PacketEvents gives up if one online player is half disconnected while the plugin is being loaded. Start again a
	 * couple of seconds later, when that player is gone, instead of running without names until a restart.
	 */
	private void startPackets(final int attempt) {
		if (!packets) return;
		try {
			PacketEvents.getAPI().init();
			manager.visuals = new Visuals(manager);
		} catch (Throwable t) {
			shutdownPackets();
			if (attempt >= 3) {
				getLogger().log(Level.WARNING, "PacketEvents could not be started, stack names are disabled", t);
				return;
			}
			getLogger().info("PacketEvents is not ready yet, starting it again in 2 seconds");
			Bukkit.getScheduler().runTaskLater(this, () -> {
				dropHandlers();
				bootPackets();
				startPackets(attempt + 1);
			}, 40L);
		}
	}

	private void bootPackets() {
		packets = false;
		try {
			SpigotPacketEventsBuilder.clearBuildCache();
			PacketEvents.setAPI(SpigotPacketEventsBuilder.build(this));
			PacketEvents.getAPI().getSettings().checkForUpdates(false).reEncodeByDefault(false);
			PacketEvents.getAPI().load();
			packets = true;
		} catch (Throwable t) {
			getLogger().log(Level.WARNING, "PacketEvents could not be loaded, stack names are disabled", t);
		}
	}

	@Override
	public void onEnable() {
		if (packets && PacketEvents.getAPI().isTerminated()) bootPackets();
		saveDefaultConfig();
		configManager = new ConfigManager(this);
		Platform platform = new Platform(this);
		manager = new Manager(this, configManager, platform, new Store(this, platform));
		startPackets(1);
		GeneralListeners listeners = new GeneralListeners(manager);
		Bukkit.getPluginManager().registerEvents(listeners, this);
		listeners.register();
		new ItemStackerCommand();
		manager.start();
		sendConsole(" ");
		sendConsole(getTag() + " &aItemStacker loaded. &6[Author lHawk_] &dv" + getDescription().getVersion() + " &7(" + manager.platform.name + ")");
		sendConsole(" ");
	}

	@Override
	public void onDisable() {
		HandlerList.unregisterAll(this);
		try {
			if (manager != null) manager.stop();
		} finally {
			shutdownPackets();
		}
		if (configManager == null) return;
		sendConsole(" ");
		sendConsole(getTag() + " &cItemStacker unloaded. &6[Author lHawk_] &dv" + getDescription().getVersion());
		sendConsole(" ");
	}

	private void shutdownPackets() {
		try {
			if (manager != null && manager.visuals != null) {
				manager.visuals.close();
				manager.visuals = null;
			}
			if (packets) {
				PacketEvents.getAPI().terminate();
				// terminate() leaves the injection in place when the start failed halfway
				PacketEvents.getAPI().getInjector().uninject();
			}
		} catch (Throwable t) {
			getLogger().log(Level.WARNING, "PacketEvents could not be stopped", t);
		}
		dropHandlers();
	}

	public void reloadPlugin() {
		reloadConfig();
		configManager = new ConfigManager(this);
		manager.reload(configManager);
	}

	private void sendConsole(String message) {
		Bukkit.getConsoleSender().sendMessage(message.replace("&", "§"));
	}
}
