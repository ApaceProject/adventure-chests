package adventurechests;

import org.jetbrains.annotations.Nullable;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

final class EventBusSubscriber
{
	private static final String ADDRESS_PROPERTY = "vienna-event-bus-address";
	private static final int DEFAULT_PORT = 5532;
	private static final String QUEUE_NAME = "buildplates";
	private static final String CHANNEL_PREFIX = "1 ";

	private static final int CONNECT_TIMEOUT_MILLIS = 5000;
	private static final long RETRY_DELAY_MILLIS = 5000;
	private static final int MAX_LINE_LENGTH = 65536;

	private final Path serverPropertiesFile;

	EventBusSubscriber(Path serverPropertiesFile)
	{
		this.serverPropertiesFile = serverPropertiesFile;
	}

	void start()
	{
		Thread thread = new Thread(this::run, "Adventure Chests event bus subscriber");
		thread.setDaemon(true);
		thread.start();
	}

	private void run()
	{
		try
		{
			String address = this.readAddress();
			if (address == null)
			{
				return;
			}

			boolean warned = false;
			for (;;)
			{
				boolean subscribed = false;
				try (Socket socket = connect(address))
				{
					OutputStream outputStream = socket.getOutputStream();
					outputStream.write(("1 SUB " + QUEUE_NAME + "\n").getBytes(StandardCharsets.US_ASCII));
					outputStream.flush();
					subscribed = true;
					warned = false;
					AdventureChests.LOGGER.info("Following buildplate instances on the event bus at {}", address);

					follow(new BufferedInputStream(socket.getInputStream()));
				}
				catch (IOException exception)
				{
					if (subscribed)
					{
						AdventureChests.LOGGER.warn("Lost the event bus at {} ({}), instances that start or stop before it is back are missed, trying again every {} s", address, exception.toString(), RETRY_DELAY_MILLIS / 1000);
					}
					else if (!warned)
					{
						AdventureChests.LOGGER.warn("Could not subscribe to {} on the event bus at {} ({}), instances that start or stop before it is up are missed, trying again every {} s", QUEUE_NAME, address, exception.toString(), RETRY_DELAY_MILLIS / 1000);
					}
					warned = true;
				}

				Thread.sleep(RETRY_DELAY_MILLIS);
			}
		}
		catch (InterruptedException exception)
		{
			return;
		}
		catch (Throwable throwable)
		{
			try
			{
				AdventureChests.LOGGER.error("Stopped following buildplate instances on the event bus", throwable);
			}
			catch (Throwable ignored)
			{
			}
		}
	}

	private static void follow(InputStream inputStream) throws IOException
	{
		for (;;)
		{
			String line = readLine(inputStream);
			if (line == null)
			{
				throw new IOException("Connection closed by the event bus");
			}
			if (!line.startsWith(CHANNEL_PREFIX))
			{
				continue;
			}

			String message = line.substring(CHANNEL_PREFIX.length());
			if (message.equals("ERR"))
			{
				throw new IOException("The event bus ended the subscription");
			}

			String[] fields = message.split(":", 3);
			if (fields.length != 3)
			{
				continue;
			}

			if (fields[1].equals("started"))
			{
				InstanceTemplates.started(fields[2]);
			}
			else if (fields[1].equals("ready"))
			{
				InstanceTemplates.ready(fields[2]);
			}
			else if (fields[1].equals("stopped"))
			{
				InstanceTemplates.stopped(fields[2]);
			}
		}
	}

	private static Socket connect(String address) throws IOException
	{
		String[] parts = address.split(":", 2);
		String host = parts[0];
		int port = DEFAULT_PORT;
		if (parts.length > 1)
		{
			try
			{
				port = Integer.parseInt(parts[1]);
			}
			catch (NumberFormatException exception)
			{
				port = DEFAULT_PORT;
			}
		}
		if (port <= 0 || port > 65535)
		{
			throw new IOException("Port number out of range in " + address);
		}

		IOException lastException = null;
		for (InetAddress inetAddress : InetAddress.getAllByName(host))
		{
			Socket socket = new Socket();
			try
			{
				socket.connect(new InetSocketAddress(inetAddress, port), CONNECT_TIMEOUT_MILLIS);
				return socket;
			}
			catch (IOException exception)
			{
				socket.close();
				lastException = exception;
			}
		}
		throw lastException != null ? lastException : new IOException("No address for " + host);
	}

	@Nullable
	private static String readLine(InputStream inputStream) throws IOException
	{
		ByteArrayOutputStream line = new ByteArrayOutputStream();
		for (;;)
		{
			int value = inputStream.read();
			if (value == -1)
			{
				return null;
			}
			if (value == '\n')
			{
				return line.toString(StandardCharsets.US_ASCII);
			}
			if (line.size() >= MAX_LINE_LENGTH)
			{
				throw new IOException("Event bus line is too long");
			}
			line.write(value);
		}
	}

	@Nullable
	private String readAddress()
	{
		String address = "";
		try (InputStream inputStream = Files.newInputStream(this.serverPropertiesFile))
		{
			Properties properties = new Properties();
			properties.load(inputStream);
			address = properties.getProperty(ADDRESS_PROPERTY, "").trim();
		}
		catch (IOException | IllegalArgumentException exception)
		{
			AdventureChests.LOGGER.warn("Could not read {}: {}", this.serverPropertiesFile, exception.toString());
		}

		if (address.isEmpty())
		{
			AdventureChests.LOGGER.warn("No {} in {}, instances are not known and zombies and skeletons behave as in vanilla", ADDRESS_PROPERTY, this.serverPropertiesFile);
			return null;
		}
		return address;
	}
}
