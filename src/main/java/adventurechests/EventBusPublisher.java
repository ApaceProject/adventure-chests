package adventurechests;

import org.jetbrains.annotations.Nullable;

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
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.regex.Pattern;

final class EventBusPublisher
{
	private static final String ADDRESS_PROPERTY = "vienna-event-bus-address";
	private static final int DEFAULT_PORT = 5532;

	private static final int QUEUE_CAPACITY = 64;
	private static final int CONNECT_TIMEOUT_MILLIS = 5000;
	private static final int READ_TIMEOUT_MILLIS = 10000;
	private static final int MAX_ATTEMPTS = 3;
	private static final long RETRY_DELAY_MILLIS = 2000;
	private static final int MAX_REPLY_LENGTH = 256;
	private static final long QUEUE_FULL_WARNING_INTERVAL_MILLIS = 60000;

	private static final Pattern NAME_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_\\-]*");

	private final Path serverPropertiesFile;
	private final BlockingQueue<Event> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);

	private long lastQueueFullWarning = Long.MIN_VALUE / 2;

	private String address = null;
	private boolean warnedNoAddress = false;

	EventBusPublisher(Path serverPropertiesFile)
	{
		this.serverPropertiesFile = serverPropertiesFile;
	}

	void start()
	{
		Thread thread = new Thread(this::run, "Adventure Chests event bus");
		thread.setDaemon(true);
		thread.start();
	}

	boolean publish(String queueName, String type, String data)
	{
		if (!isValidName(queueName) || !isValidName(type) || !isValidData(data))
		{
			AdventureChests.LOGGER.warn("Not sending {} to {}, the event bus would reject it", type, queueName);
			return false;
		}

		if (!this.queue.offer(new Event(queueName, type, data)))
		{
			long now = System.currentTimeMillis();
			if (now - this.lastQueueFullWarning >= QUEUE_FULL_WARNING_INTERVAL_MILLIS)
			{
				this.lastQueueFullWarning = now;
				AdventureChests.LOGGER.warn("Not sending {} to {}, too many events are waiting to be sent", type, queueName);
			}
			return false;
		}

		return true;
	}

	static boolean isValidName(String name)
	{
		return NAME_PATTERN.matcher(name).matches();
	}

	static boolean isValidData(String data)
	{
		for (int index = 0; index < data.length(); index++)
		{
			char character = data.charAt(index);
			if (character < 32 || character >= 127)
			{
				return false;
			}
		}
		return true;
	}

	private void run()
	{
		for (;;)
		{
			Event event;
			try
			{
				event = this.queue.take();
			}
			catch (InterruptedException exception)
			{
				return;
			}

			try
			{
				this.send(event);
			}
			catch (InterruptedException exception)
			{
				return;
			}
			catch (Throwable throwable)
			{
				try
				{
					AdventureChests.LOGGER.warn("Could not send {} to {}", event.type, event.queueName, throwable);
				}
				catch (Throwable ignored)
				{
				}
			}
		}
	}

	private void send(Event event) throws InterruptedException
	{
		String address = this.getAddress();
		if (address == null)
		{
			return;
		}

		for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++)
		{
			String reply;
			try
			{
				reply = this.sendOnce(address, event);
			}
			catch (IOException exception)
			{
				AdventureChests.LOGGER.warn("Could not send {} to {} through the event bus at {} (attempt {} of {}): {}", event.type, event.queueName, address, attempt, MAX_ATTEMPTS, exception.toString());
				if (attempt < MAX_ATTEMPTS)
				{
					Thread.sleep(RETRY_DELAY_MILLIS);
				}
				continue;
			}

			if ("1 ACK".equals(reply))
			{
				AdventureChests.LOGGER.info("Sent {} to {}", event.type, event.queueName);
			}
			else
			{
				AdventureChests.LOGGER.warn("Event bus did not accept {} to {}, it answered {}", event.type, event.queueName, reply);
			}
			return;
		}

		AdventureChests.LOGGER.warn("Gave up sending {} to {}", event.type, event.queueName);
	}

	private String sendOnce(String address, Event event) throws IOException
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

		Socket socket = connect(host, port);
		try
		{
			socket.setSoTimeout(READ_TIMEOUT_MILLIS);

			OutputStream outputStream = socket.getOutputStream();
			outputStream.write(("1 PUB\n1 SEND " + event.queueName + ":" + event.type + ":" + event.data + "\n").getBytes(StandardCharsets.US_ASCII));
			outputStream.flush();

			String reply = readLine(socket.getInputStream());
			if (reply == null)
			{
				throw new IOException("Connection closed without an answer");
			}

			try
			{
				outputStream.write("1 CLOSE\n".getBytes(StandardCharsets.US_ASCII));
				outputStream.flush();
			}
			catch (IOException ignored)
			{
			}

			return reply;
		}
		finally
		{
			try
			{
				socket.close();
			}
			catch (IOException ignored)
			{
			}
		}
	}

	private static Socket connect(String host, int port) throws IOException
	{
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
			if (line.size() >= MAX_REPLY_LENGTH)
			{
				throw new IOException("Event bus answer is too long");
			}
			line.write(value);
		}
	}

	@Nullable
	private String getAddress()
	{
		if (this.address != null)
		{
			return this.address;
		}

		String address = null;
		try (InputStream inputStream = Files.newInputStream(this.serverPropertiesFile))
		{
			Properties properties = new Properties();
			properties.load(inputStream);
			address = properties.getProperty(ADDRESS_PROPERTY, "").trim();
		}
		catch (IOException | IllegalArgumentException exception)
		{
			if (!this.warnedNoAddress)
			{
				AdventureChests.LOGGER.warn("Could not read {}: {}", this.serverPropertiesFile, exception.toString());
			}
		}

		if (address == null || address.isEmpty())
		{
			if (!this.warnedNoAddress)
			{
				AdventureChests.LOGGER.warn("No {} in {}, adventure chests will not be reported", ADDRESS_PROPERTY, this.serverPropertiesFile);
				this.warnedNoAddress = true;
			}
			return null;
		}

		this.address = address;
		return address;
	}

	private record Event(String queueName, String type, String data)
	{
	}
}
