package adventurechests;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

final class LogLines extends AbstractAppender implements AutoCloseable
{
	private final Logger logger = (Logger) LogManager.getLogger("adventure_chests");
	private final List<String> lines = new CopyOnWriteArrayList<>();

	LogLines()
	{
		super("adventure_chests_test", null, null, true, Property.EMPTY_ARRAY);
		this.start();
		this.logger.addAppender(this);
	}

	@Override
	public void append(LogEvent event)
	{
		this.lines.add(event.getLevel() + " " + event.getMessage().getFormattedMessage());
	}

	List<String> about(String instanceId)
	{
		return this.lines.stream().filter(line -> line.contains(instanceId)).toList();
	}

	@Override
	public void close()
	{
		this.logger.removeAppender(this);
		this.stop();
	}
}
