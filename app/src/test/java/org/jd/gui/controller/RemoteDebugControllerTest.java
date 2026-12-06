/*
 * Copyright 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 */

package org.jd.gui.controller;

import com.sun.jdi.ThreadReference;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.event.Event;
import com.sun.jdi.event.EventQueue;
import com.sun.jdi.event.VMDeathEvent;
import com.sun.jdi.event.VMDisconnectEvent;
import org.jd.gui.model.configuration.Configuration;
import org.jd.gui.model.debug.DebugThread;
import org.jd.gui.model.debug.DebugVariableNode;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import javax.swing.SwingUtilities;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Drives the ends of a debug session which the GUI tests reach only by a race, as they depend on when the debuggee
 * and the event loop notice that the VM is gone: a stale event of a replaced VM, an event of the current VM, a
 * failure of the event queue, and a disconnection of a session which is already over.
 */
class RemoteDebugControllerTest {

    @Test
    void staleVmDisconnectEventKeepsTheNewSession() throws ReflectiveOperationException {
        assertStaleEventKeepsTheNewSession(proxy(VMDisconnectEvent.class));
    }

    @Test
    void staleVmDeathEventKeepsTheNewSession() throws ReflectiveOperationException {
        assertStaleEventKeepsTheNewSession(proxy(VMDeathEvent.class));
    }

    @Test
    void vmDisconnectEventOfTheCurrentVmEndsTheSession() throws Exception {
        assertEventOfTheCurrentVmEndsTheSession(proxy(VMDisconnectEvent.class));
    }

    @Test
    void vmDeathEventOfTheCurrentVmEndsTheSession() throws Exception {
        assertEventOfTheCurrentVmEndsTheSession(proxy(VMDeathEvent.class));
    }

    @Test
    void failingEventQueueOfTheCurrentVmEndsTheSession() throws Exception {
        Fixture fixture = new Fixture();
        VirtualMachine vm = vmWithQueue(() -> {
            throw new IllegalStateException("the VM is gone");
        });
        fixture.attach(vm);

        runEventLoop(fixture.debugger, vm);

        fixture.assertEnded();
    }

    @Test
    void failingEventQueueOfAReplacedVmLeavesTheNewSession() throws Exception {
        Fixture fixture = new Fixture();
        // The loop of a replaced VM does not even start, so it is its first call which fails.
        VirtualMachine replacedVm = handler(VirtualMachine.class, (method, args) -> {
            throw new IllegalStateException("the VM is gone: " + method.getName());
        });
        VirtualMachine currentVm = proxy(VirtualMachine.class);
        fixture.attach(currentVm);

        runEventLoop(fixture.debugger, replacedVm);

        fixture.assertStillAttached(currentVm);
    }

    @Test
    void interruptedEventLoopKeepsTheInterruptionAndTheSession() throws Exception {
        Fixture fixture = new Fixture();
        VirtualMachine vm = vmWithQueue(() -> {
            throw new InterruptedException();
        });
        fixture.attach(vm);

        try {
            runEventLoop(fixture.debugger, vm);
            assertTrue(Thread.currentThread().isInterrupted(), "the interruption is passed on to the thread");
        } finally {
            Thread.interrupted(); // never leave the flag set for the next test
        }

        fixture.assertStillAttached(vm);
    }

    @Test
    void disconnectOfAConnectedSessionDisposesTheVmAndEndsTheSession() throws Exception {
        Fixture fixture = new Fixture();
        AtomicInteger disposed = new AtomicInteger();
        fixture.attach(vmDisposing(disposed));

        fixture.debugger.disconnect();

        assertEquals(1, disposed.get(), "the VM is disposed");
        fixture.assertEnded();
    }

    @Test
    void disconnectOfASessionAlreadyOverOnlyDisposesTheVm() throws Exception {
        Fixture fixture = new Fixture();
        AtomicInteger disposed = new AtomicInteger();
        VirtualMachine vm = vmDisposing(disposed);
        fixture.attach(vm);
        set(fixture.debugger, "connected", false); // the event loop has already seen the VM go

        fixture.debugger.disconnect();
        fixture.controller.flush();

        assertEquals(1, disposed.get(), "the VM is disposed");
        assertTrue(fixture.controller.calls.isEmpty(), "the session is not disconnected a second time");
    }

    private static void assertStaleEventKeepsTheNewSession(Event staleEvent) throws ReflectiveOperationException {
        // No collaborator is touched by an event of a VM which is not the current one.
        RemoteDebugController debugger = new RemoteDebugController(null, null, null);
        VirtualMachine currentVm = proxy(VirtualMachine.class);
        VirtualMachine replacedVm = proxy(VirtualMachine.class);
        set(debugger, "virtualMachine", currentVm);
        set(debugger, "connected", true);

        boolean suspended = handleEvent(debugger, replacedVm, staleEvent);

        assertTrue(suspended, "the event keeps its event set suspended, as the one of the current VM does");
        assertSame(currentVm, get(debugger, "virtualMachine"));
        assertTrue((Boolean) get(debugger, "connected"), "the new session is still connected");
    }

    private static void assertEventOfTheCurrentVmEndsTheSession(Event event) throws Exception {
        Fixture fixture = new Fixture();
        VirtualMachine vm = proxy(VirtualMachine.class);
        fixture.attach(vm);

        boolean suspended = handleEvent(fixture.debugger, vm, event);

        assertTrue(suspended, "the event set of the end of a session is never resumed by the loop");
        fixture.assertEnded();
    }

    /** A debugger attached to a VM, with a controller which records what the end of a session asks of it. */
    private static final class Fixture {
        final RecordingController controller = allocate(RecordingController.class);
        final RemoteDebugController debugger;

        Fixture() {
            controller.calls = new CopyOnWriteArrayList<>();
            Map<String, String> preferences = new HashMap<>();
            Configuration configuration = allocate(PreferencesConfiguration.class);
            ((PreferencesConfiguration) configuration).preferences = preferences;
            debugger = new RemoteDebugController(configuration, controller, null);
        }

        void attach(VirtualMachine vm) throws ReflectiveOperationException {
            set(debugger, "virtualMachine", vm);
            set(debugger, "connected", true);
        }

        void assertEnded() throws Exception {
            controller.flush();
            assertFalse((Boolean) get(debugger, "connected"), "the session is disconnected");
            assertNull(get(debugger, "virtualMachine"), "the VM is forgotten");
            assertTrue(controller.calls.contains("setDebugConnected(false)"), "the views are told: " + controller.calls);
        }

        void assertStillAttached(VirtualMachine vm) throws Exception {
            controller.flush();
            assertTrue((Boolean) get(debugger, "connected"), "the session is still connected");
            assertSame(vm, get(debugger, "virtualMachine"));
            assertTrue(controller.calls.isEmpty(), "the views are left alone: " + controller.calls);
        }
    }

    /** Records the calls the end of a session makes on the views, in place of the real window. */
    static class RecordingController extends MainController {
        List<String> calls;

        RecordingController() {
            super(null); // never run: the instance is allocated without a constructor
        }

        void flush() throws InvocationTargetException, InterruptedException {
            SwingUtilities.invokeAndWait(() -> { }); // the updates of the views are queued on the event thread
        }

        @Override
        void setDebugStepActionsEnabled(boolean enabled) {
            calls.add("setDebugStepActionsEnabled(" + enabled + ")");
        }

        @Override
        void setDebugConnected(boolean connected) {
            calls.add("setDebugConnected(" + connected + ")");
        }

        @Override
        void clearDebugExecutionLine() {
            calls.add("clearDebugExecutionLine()");
        }

        @Override
        void showDebugVariables(String title, List<DebugVariableNode> variables) {
            calls.add("showDebugVariables()");
        }

        @Override
        void showDebugStackFrames(List<DebugThread> threads) {
            calls.add("showDebugStackFrames()");
        }

        @Override
        void showDebugBreakpoints(List<String[]> breakpoints) {
            calls.add("showDebugBreakpoints()");
        }

        @Override
        void showDebugExpressions(List<DebugVariableNode> expressions) {
            calls.add("showDebugExpressions()");
        }
    }

    /** Keeps the preferences in memory, in place of the file of the application. */
    static class PreferencesConfiguration extends Configuration {
        Map<String, String> preferences;

        PreferencesConfiguration() {
            super();
        }

        @Override
        public Map<String, String> getPreferences() {
            return preferences;
        }
    }

    private interface QueueBehavior {
        void remove() throws Exception;
    }

    private static VirtualMachine vmWithQueue(QueueBehavior behavior) {
        EventQueue queue = handler(EventQueue.class, (method, args) -> {
            if ("remove".equals(method.getName())) {
                behavior.remove();
            }
            throw new UnsupportedOperationException(method.getName());
        });
        return handler(VirtualMachine.class, (method, args) -> {
            if ("eventQueue".equals(method.getName())) {
                return queue;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static VirtualMachine vmDisposing(AtomicInteger disposed) {
        return handler(VirtualMachine.class, (method, args) -> {
            if ("dispose".equals(method.getName())) {
                disposed.incrementAndGet();
                return null;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static boolean handleEvent(RemoteDebugController debugger, VirtualMachine owner, Event event)
            throws ReflectiveOperationException {
        Method method = RemoteDebugController.class.getDeclaredMethod("handleEvent",
            VirtualMachine.class, Event.class, Set.class, Set.class);
        method.setAccessible(true);
        return (Boolean) method.invoke(debugger, owner, event, new HashSet<ThreadReference>(), new HashSet<ThreadReference>());
    }

    private static void runEventLoop(RemoteDebugController debugger, VirtualMachine owner) throws ReflectiveOperationException {
        Method method = RemoteDebugController.class.getDeclaredMethod("runEventLoop", VirtualMachine.class);
        method.setAccessible(true);
        method.invoke(debugger, owner);
    }

    private static void set(Object target, String name, Object value) throws ReflectiveOperationException {
        Field field = RemoteDebugController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Object get(Object target, String name) throws ReflectiveOperationException {
        Field field = RemoteDebugController.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    /** Creates an instance without running a constructor, as the ones of the controllers build the real window. */
    private static <T> T allocate(Class<T> type) {
        try {
            Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
            unsafe.setAccessible(true);
            return type.cast(((Unsafe) unsafe.get(null)).allocateInstance(type));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private interface Behavior {
        Object invoke(Method method, Object[] args) throws Throwable;
    }

    private static <T> T handler(Class<T> type, Behavior behavior) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> switch (method.getName()) {
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> type.getSimpleName() + "@" + System.identityHashCode(proxy);
            default -> behavior.invoke(method, args);
        }));
    }

    private static <T> T proxy(Class<T> type) {
        return handler(type, (method, args) -> {
            throw new UnsupportedOperationException(method.getName());
        });
    }
}
