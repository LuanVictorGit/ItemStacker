package me.itemstacker.utils;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelPipeline;

/** The server's network channels, read without PacketEvents so that leftovers of a dead instance can be removed. */
public final class Channels {

	private Channels() {}

	/** Removes every handler named prefix*suffix from the listening and the connected channels; returns how many. */
	public static int drop(String prefix, String suffix) {
		int dropped = 0;
		for (Channel channel : all()) {
			try {
				ChannelPipeline pipeline = channel.pipeline();
				for (String name : pipeline.names()) {
					if (!name.startsWith(prefix) || !name.endsWith(suffix) || pipeline.context(name) == null) continue;
					pipeline.remove(name);
					dropped++;
				}
			} catch (RuntimeException ignored) {
				// the connection closed meanwhile
			}
		}
		return dropped;
	}

	/** Empty on servers whose internals have other names (Spigot, or before Paper 1.20.5). */
	private static List<Channel> all() {
		List<Channel> channels = new ArrayList<>();
		try {
			Object server = Bukkit.getServer().getClass().getMethod("getServer").invoke(Bukkit.getServer());
			Object listener = server.getClass().getMethod("getConnection").invoke(server);
			for (Object future : list(listener, "channels")) channels.add(((ChannelFuture) future).channel());
			for (Object connection : list(listener, "connections")) {
				Object channel = connection.getClass().getField("channel").get(connection);
				if (channel != null) channels.add((Channel) channel);
			}
		} catch (ReflectiveOperationException | RuntimeException ignored) {
		}
		return channels;
	}

	private static List<Object> list(Object holder, String name) throws ReflectiveOperationException {
		Field field = holder.getClass().getDeclaredField(name);
		field.setAccessible(true);
		List<?> source = (List<?>) field.get(holder);
		synchronized (source) {
			return new ArrayList<>(source);
		}
	}
}
