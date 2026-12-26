package com.butaca.core.booking;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.function.Predicate;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.framework.Advised;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.transaction.event.TransactionalEventListener;

/** Goes between the messages and their listeners, inside the transaction of each listener if it has one. */
public final class MessageFaults implements BeanPostProcessor, MethodInterceptor {

    private final List<Fault> faults = new CopyOnWriteArrayList<>();

    private sealed interface Fault {}

    /** Before the listener starts, or after it finishes and before anyone knows. */
    public enum Moment {
        BEFORE,
        AFTER
    }

    private record Failure(Class<?> type, Moment moment) implements Fault {}

    /** Keeps messages in the hands of their listeners, which do not start until the test says so. */
    public static final class Hold implements Fault {

        private final Predicate<Object> which;
        private final boolean onlyOne;
        private final List<Object> held = new CopyOnWriteArrayList<>();
        private final CountDownLatch end = new CountDownLatch(1);
        private volatile boolean processStopped;

        private Hold(Predicate<Object> which, boolean onlyOne) {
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
        void stopProcess() {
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
            super("Fails on purpose");
        }
    }

    /** The next message of this type, only once. */
    public void failNext(Class<?> type, Moment moment) {
        faults.add(new Failure(type, moment));
    }

    /** The next message of this type. The ones after it go on. */
    public Hold holdNext(Class<?> type) {
        return add(new Hold(type::isInstance, true));
    }

    /** Every message of these types until it is released. */
    public Hold holdAll(Set<Class<?>> types) {
        return add(new Hold(message -> types.contains(message.getClass()), false));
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
    void clear() {
        faults.clear();
    }

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        var message = invocation.getArguments().length == 1 ? invocation.getArguments()[0] : null;
        if (message == null) {
            return invocation.proceed();
        }
        var failure = takeFailure(message);
        if (failure == Moment.BEFORE) {
            throw new FailsOnPurpose();
        }
        holdIfAsked(message);
        var result = invocation.proceed();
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
        }
        return null;
    }

    private void holdIfAsked(Object message) {
        for (Fault fault : faults) {
            if (fault instanceof Hold hold && hold.which.test(message) && (!hold.onlyOne || faults.remove(hold))) {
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
        return bean;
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
