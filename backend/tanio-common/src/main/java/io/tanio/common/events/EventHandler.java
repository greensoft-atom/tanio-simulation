package io.tanio.common.events;

/**
 * Does the work for one type of event. Every service has its handlers in the module "events"; a Spring bean is enough,
 * it's found by its type. The handler runs in a transaction together with the note that the event is done.
 * If it throws an exception, everything is undone and the event comes again later.
 *
 * @param <T> the data class of the event. Its simple name is the type of the event
 */
public interface EventHandler<T> {

    Class<T> type();

    void handle(Event event, T data);
}
