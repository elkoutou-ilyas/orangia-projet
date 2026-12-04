package com.orangia.service;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.BiFunction;

/** Utilitaires de doubles de test RH, sans connexion PostgreSQL. */
final class RHTestSupport {
    private RHTestSupport() {}

    static <T> T stub(Class<T> type, BiFunction<Method, Object[], Object> behavior) {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" -> "Stub(" + type.getSimpleName() + ")";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                };
            }
            Object value = behavior.apply(method, args == null ? new Object[0] : args);
            if (value != null || !method.getReturnType().isPrimitive()) return value;
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == int.class) return 0;
            if (method.getReturnType() == long.class) return 0L;
            if (method.getReturnType() == double.class) return 0D;
            if (method.getReturnType() == float.class) return 0F;
            if (method.getReturnType() == short.class) return (short) 0;
            if (method.getReturnType() == byte.class) return (byte) 0;
            if (method.getReturnType() == char.class) return '\0';
            return null;
        };
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}