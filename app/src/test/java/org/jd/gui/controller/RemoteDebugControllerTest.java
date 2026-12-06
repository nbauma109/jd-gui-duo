/*
 * Copyright 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 */

package org.jd.gui.controller;

import com.sun.jdi.ThreadReference;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.event.Event;
import com.sun.jdi.event.VMDeathEvent;
import com.sun.jdi.event.VMDisconnectEvent;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The event loop of a VM may deliver the disconnection of that VM after a new connection has replaced it: the
 * event must then not disconnect the new session.  The GUI tests only reach this by a race, so it is driven here.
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

    private static boolean handleEvent(RemoteDebugController debugger, VirtualMachine owner, Event event)
            throws ReflectiveOperationException {
        Method method = RemoteDebugController.class.getDeclaredMethod("handleEvent",
            VirtualMachine.class, Event.class, Set.class, Set.class);
        method.setAccessible(true);
        return (Boolean) method.invoke(debugger, owner, event, new HashSet<ThreadReference>(), new HashSet<ThreadReference>());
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

    private static <T> T proxy(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> switch (method.getName()) {
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> type.getSimpleName() + "@" + System.identityHashCode(proxy);
            default -> throw new UnsupportedOperationException(method.getName());
        }));
    }
}
