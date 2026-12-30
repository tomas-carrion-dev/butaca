package com.butaca.core.booking;

import com.butaca.messaging.IncomingMessages;
import com.butaca.messaging.IncomingMessages.Handler;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.jspecify.annotations.Nullable;
import org.springframework.aop.framework.Advised;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.modulith.events.support.EventExternalizerModuleListener;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Goes between the messages and whoever handles them. For a listener of the process, inside its transaction if it
 * has one. For what arrives through Kafka, outside: after a failure at the end, the work is saved, but Kafka
 * does not know it.
 *
 * <p>It can also hold a message before it leaves for Kafka. There, each one has its own thread and the others go
 * on. A group handles one at a time, so holding one that arrived also holds the ones behind it.
 */
public final class MessageFaults implements BeanPostProcessor, MethodInterceptor {

    private final List<Fault> faults = new CopyOnWriteArrayList<>();
    private final AtomicInteger failures = new AtomicInteger();

    private sealed interface Fault {}

    /** Where a message passes. One of the process has only the first place, and one of Kafka the other two. */
    private enum Place {
        LISTENER,
        BEFORE_KAFKA,
        AFTER_KAFKA
    }

    private static final Set<Place> HANDLING = Set.of(Place.LISTENER, Place.AFTER_KAFKA);
    private static final Set<Place> ON_ITS_WAY = Set.of(Place.LISTENER, Place.BEFORE_KAFKA);

    /** Before the listener starts, or after it finishes and before anyone knows. */
    public enum Moment {
        BEFORE,
        AFTER
    }

    private record Failure(Class<?> type, Moment moment) implements Fault {}

    /** One of every so many messages, for as long as the application runs. */
    private record Chance(Random random, int oneIn) implements Fault {

        @Nullable Moment next() {
            return random.nextInt(oneIn) > 0 ? null : random.nextBoolean() ? Moment.BEFORE : Moment.AFTER;
        }
    }

    /** Keeps messages, whose listeners do not start until the test says so. */
    public static final class Hold implements Fault {

        private final Set<Place> places;
        private final Predicate<Object> which;
        private final boolean onlyOne;
        private final List<Object> held = new CopyOnWriteArrayList<>();
        private final CountDownLatch end = new CountDownLatch(1);
        private volatile boolean processStopped;

        private Hold(Set<Place> places, Predicate<Object> which, boolean onlyOne) {
            this.places = places;
            this.which = which;
            this.onlyOne = onlyOne;
        }

        /** How many messages it keeps, or kept. */
        public int size() {
            return held.size();
        }

        public void release() {
            end.countDown();
        }

        /** The listeners never do their work, as when the process stops. */
        public void stopProcess() {
            processStopped = true;
            end.countDown();
        }

        /** It ignores the interruption that comes with an orderly shutdown, which a real stop does not give. */
        private void keep() {
            boolean waiting = true;
            while (waiting) {
                try {
                    end.await();
                    waiting = false;
                } catch (InterruptedException _) {
                    // Keeps waiting
                }
            }
            if (processStopped) {
                throw new FailsOnPurpose();
            }
        }
    }

    static final class FailsOnPurpose extends RuntimeException {

        private static final long serialVersionUID = 1L;

        FailsOnPurpose() {
            // Without its stack: random runs log thousands of them
            super("Fails on purpose", null, false, false);
        }
    }

    /** The next message of this type, only once. */
    public void failNext(Class<?> type, Moment moment) {
        faults.add(new Failure(type, moment));
    }

    /** Any message, at random. */
    public void failSome(Random random, int oneIn) {
        faults.add(new Chance(random, oneIn));
    }

    /** How many listeners have failed. */
    public int failures() {
        return failures.get();
    }

    /** The next message of this type, in the hands of whoever handles it. */
    public Hold holdNext(Class<?> type) {
        return add(new Hold(HANDLING, type::isInstance, true));
    }

    /** The next message of this type, before Kafka if it goes through it. The ones after it go on. */
    public Hold holdNextOnItsWay(Class<?> type) {
        return add(new Hold(ON_ITS_WAY, type::isInstance, true));
    }

    /** Every message of these types until it is released, before Kafka if it goes through it. */
    public Hold holdAllOnTheirWay(Set<Class<?>> types) {
        return add(new Hold(ON_ITS_WAY, message -> types.contains(message.getClass()), false));
    }

    /** Every message from now on, as the first half of a stop of the process. */
    public Hold holdEverything() {
        return add(new Hold(Set.of(Place.values()), _ -> true, false));
    }

    private Hold add(Hold hold) {
        faults.add(hold);
        return hold;
    }

    /** True when every failure and every hold of one message has happened. */
    public boolean allHappened() {
        return faults.stream().allMatch(fault -> fault instanceof Hold hold && !hold.onlyOne);
    }

    /** Forgets what has not happened. */
    public void clear() {
        faults.clear();
    }

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        var message = invocation.getArguments().length == 1 ? invocation.getArguments()[0] : null;
        return message == null ? invocation.proceed() : handle(message, Place.LISTENER, invocation::proceed);
    }

    /** It only holds: what fails is always whoever handles the message. */
    private Object send(MethodInvocation invocation) throws Throwable {
        if (invocation.getMethod().getName().equals("externalize")) {
            holdIfAsked(invocation.getArguments()[0], Place.BEFORE_KAFKA);
        }
        return invocation.proceed();
    }

    @FunctionalInterface
    private interface Work<E extends Throwable> {
        @Nullable Object run() throws E;
    }

    private <E extends Throwable> @Nullable Object handle(Object message, Place place, Work<E> work) throws E {
        var failure = takeFailure(message);
        if (failure != null) {
            failures.incrementAndGet();
        }
        if (failure == Moment.BEFORE) {
            throw new FailsOnPurpose();
        }
        holdIfAsked(message, place);
        var result = work.run();
        if (failure == Moment.AFTER) {
            throw new FailsOnPurpose();
        }
        return result;
    }

    private Moment takeFailure(Object message) {
        for (Fault fault : faults) {
            if (fault instanceof Failure(var type, var moment) && type.isInstance(message) && faults.remove(fault)) {
                return moment;
            }
            if (fault instanceof Chance chance) {
                return chance.next();
            }
        }
        return null;
    }

    private void holdIfAsked(Object message, Place place) {
        for (Fault fault : faults) {
            if (fault instanceof Hold hold
                    && hold.places.contains(place)
                    && hold.which.test(message)
                    && (!hold.onlyOne || faults.remove(hold))) {
                hold.held.add(message);
                hold.keep();
            }
        }
    }

    /** The last one of the chain, so it is as close to the listener as possible. */
    @Override
    public Object postProcessAfterInitialization(Object bean, String name) {
        if (bean instanceof Advised proxy && isListener(AopUtils.getTargetClass(bean))) {
            proxy.addAdvice(this);
        }
        if (bean instanceof Advised proxy && AopUtils.getTargetClass(bean) == EventExternalizerModuleListener.class) {
            proxy.addAdvice((MethodInterceptor) this::send);
        }
        return bean instanceof IncomingMessages incoming ? withFaults(incoming) : bean;
    }

    private IncomingMessages withFaults(IncomingMessages incoming) {
        return new IncomingMessages(
                incoming.group(),
                incoming.topics(),
                incoming.handlers().entrySet().stream()
                        .collect(Collectors.toMap(Map.Entry::getKey, entry -> withFaults(entry.getValue()))));
    }

    private <T> Handler<T> withFaults(Handler<T> handler) {
        return new Handler<>(
                handler.javaType(),
                message -> handle(message, Place.AFTER_KAFKA, () -> {
                    handler.action().accept(message);
                    return null;
                }));
    }

    private static boolean isListener(Class<?> type) {
        return type.getName().startsWith("com.butaca.core.")
                && !MethodIntrospector.selectMethods(
                                type,
                                (java.lang.reflect.Method method) ->
                                        AnnotatedElementUtils.hasAnnotation(method, TransactionalEventListener.class))
                        .isEmpty();
    }
}
